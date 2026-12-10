# CikVerify SDK 契约文档 v1（Java / Node / 浏览器）

> 目标：下游项目接入只需要「引依赖 + 配置 + 一个前端调用」，不感知 HMAC、ticket、服务端细节。
> 服务端契约见 [服务接口文档 v1](服务接口文档-v1.md)、[管理接口文档 v1](管理接口文档-v1.md)。

## 1. 总体流程

```
浏览器 ──▶ 项目后端 /api/captcha/challenge ──签名──▶ captcha 服务 /v1/challenge
浏览器 ──▶ 项目后端 /api/captcha/verify    ──签名──▶ captcha 服务 /v1/verify
                                   └─ 成功：项目后端签发 ticket（存项目自己的 Redis，默认 120s）
浏览器把 ticket 随业务请求提交；项目后端消费 ticket 后执行业务
```

## 2. Java SDK

- Maven 坐标：`cn.cikian:captcha-client-spring-boot-starter:${revision}`
- 包名：`cn.cikian.captcha.client`
- 自动装配，无需手写 Controller。

### 2.1 配置

```yaml
ck:
  captcha:
    enabled: true
    service-url: https://captcha.example.com
    app-id: ck-shop
    app-secret: ${CAPTCHA_APP_SECRET}
    timeout-millis: 3000
    endpoints:
      challenge-path: /api/captcha/challenge
      verify-path: /api/captcha/verify
    ticket-store: redis        # redis | memory（memory 仅本地开发）
    ticket-ttl-seconds: 120
    ticket-bind-ua: true

  # 项目自己的 Redis（crydis，SDK 已内置，无需引入 spring-boot-starter-data-redis）
  crydis:
    enable: true
    host: ${REDIS_HOST:127.0.0.1}
    port: ${REDIS_PORT:6379}
    password: ${REDIS_PASSWORD:}
    database: ${REDIS_DB:0}
    timeout: 2000              # 毫秒
    max-active: 16             # 连接池
    max-idle: 8
    min-idle: 0
    max-wait: 2000             # 毫秒
```

- 启动时 appSecret 为空/少于 32 字符 → 启动失败（fail-fast）。
- Redis 配置来源优先级：`ck.crydis.*` > `spring.data.redis.*`（Boot 2.4+）> `spring.redis.*`（Boot 2.4 之前）；宿主已自行初始化 crydis 时复用其连接池。
- `ticket-store=redis` 时必须能通过上述配置连上 Redis，否则启动失败（fail-fast）；`ticket-store=memory` 时无需任何 Redis 依赖（SDK 已内置 crydis 并自行引导，不再通过反射隔离类型）。
- 若宿主同时使用 `captcha-springboot-starter`，其 Redis 缓存可用 `captcha.redis.enabled=false` 显式关闭（回落到本地缓存）。
- 服务端不可用/超时：SDK 返回 `5000`，下游按 fail-closed 处理。

### 2.2 自动注册的接口

`POST {endpoints.challenge-path}`：转发 `{type, clientIp}`，返回服务端 `ApiResponse<ImageCaptchaVO>`。
`POST {endpoints.verify-path}`：转发 `{id, data}`；服务端 200 时签发 ticket，返回：

```json
{ "code": 200, "msg": "OK", "data": { "ticket": "32字节base64url" } }
```

失败时返回服务端业务码（4000/4001/403/4290/5000）。

### 2.3 Ticket

- 值：32 字节随机数的 base64url（43 字符）。
- Redis key：`captcha:ticket:{appId}:{ticket}`（**项目自己的 Redis**）。
- value JSON：`{ "ip": "...", "uaHash": "...", "createdAt": 1792330000000 }`，TTL 默认 120s。
- 消费必须一次性且原子：crydis `GETSET` 写入占位符 + `DEL`（兼容 Redis 3.0，不使用 `GETDEL`）；并发下只有一个调用方能拿到原值。
- 校验 IP + UA hash（`ticket-bind-ua=false` 可关闭 UA 绑定）。
- API：
  - `CaptchaTicketService.consume(ticket, HttpServletRequest)` → boolean
  - `CaptchaTicketService.peek(ticket, HttpServletRequest)` → boolean（只校验不消费，可选）
- 业务代码失败需要重试时，业务设计上应重新走验证码流程，不建议 peek 后复用。

### 2.4 HMAC 客户端

- 与 服务接口文档-v1.md §2.1 完全一致，使用原始 JSON 字节。
- 超时 3s；**不重试**（非幂等 + 防放大）。
- nonce：UUID（无横线，32 字符）；timestamp：秒级。
- 禁止在日志里输出 secret / canonical / body。

## 3. Node SDK

- 包名：`@cikian/captcha-client`
- 同时支持 ESM / CJS，Node ≥ 18（内置 `fetch`、`node:crypto`）。
- Ticket Store：
  - `RedisTicketStore`（生产，基于 `ioredis`，Lua GET+DEL 兼容 Redis 3.0）
  - `MemoryTicketStore`（仅开发，启动打印警告）
  - `ioredis` 作为 optional peer dependency，动态导入。
- 适配器：
  - `createH3Handlers(options)`：Nitro/h3（Nuxt）。
  - `createExpressRouter(options)`：Express / Connect 风格。
  - `createNodeHandler(options)`：通用 `(req,res)`，便于 Fastify/Koa 自行包装。
- 核心类 `CaptchaClient`：`challenge(type)`、`verify(id, data)`、`consumeTicket(ticket, {ip,userAgent})`。
- 配置字段与 Java SDK 对齐（serviceUrl/appId/appSecret/timeoutMillis/ticketTtlSeconds/endpoints）。
- 不重试、fail-closed；错误统一抛 `CaptchaClientError`，带 `code`。

## 4. 浏览器封装

- 包名：`@cikian/captcha-web`
- 框架无关核心：`createCaptcha(options)` → `{ open(): Promise<string /*ticket*/>, destroy(), setLocale(), isOpen }`
- 必须兼容 Vue 2 / Vue 3，并提供适配：
  - `@cikian/captcha-web/vue3`：`useCaptcha()` 组合式函数 / `CaptchaPlugin`
  - `@cikian/captcha-web/vue2`：`Vue.use(CaptchaPlugin)`
  - 也支持原生 JS、React、Angular（核心 API 不依赖框架）。
- 加载 `tac` 静态资源：
  - `assetBaseUrl` 默认使用官方 CDN `https://cdn.cap.cikian.cn/assets/tac`；只有自托管/私有 CDN 时才覆盖。
  - 默认加载 `tac/js/tac.min.js`，失败自动回退 `tac/js/tac.js`；兼容自备旧版 `load.min.js` 的 `window.loadTAC`（官方 tac 包不包含该文件）。
- 接口路径：`challengeUrl`、`verifyUrl` 指向**下游项目自己**的接口（同源），默认 `/api/captcha/challenge|verify`。
- 成功判定：`res.code === 200`，从 `res.data.ticket` 取票。
- 失败/关闭：`validFail` 时重新拉取；关闭 reject 或 resolve(null) 可配置（默认 reject `{reason:"closed"}`）。
- 支持主题：`logoUrl`、按钮/背景图、滑轨颜色等透传给 tac。
- 国际化：默认中文；宿主通过 `messages` 传入自己的翻译，缺失字段回退中文；`locale` 仅影响 `lang`/`aria-label`；`setLocale()` 在下一次 `open()` 生效。
- 发布约束：对外只发布 `dist/` + 生产压缩 `tac/`，不包含前端源码；使用方只能依赖 npm 包，不允许修改前端源码。
- 不引入任何统计脚本；不硬编码域名。

## 5. 下游接入最小步骤

1. 后端加 Starter 依赖 + 4 行配置 + 环境变量注入 `appSecret`。
2. 前端安装 `@cikian/captcha-web`（或直接使用默认提供的 JS 包），在发信/登录按钮处调用 `open()`，把 ticket 随业务请求提交。
3. 后端业务接口用 `CaptchaTicketService.consume(ticket, request)` 校验 ticket。
