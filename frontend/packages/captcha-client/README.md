# @cikian/captcha-client

CikVerify 官方 Node SDK：在**你的后端**完成 HMAC 签名、转发 challenge/verify，并签发与消费一次性 ticket。

- 安装：`npm i @cikian/captcha-client`（用 Redis 存 ticket 时再装 `ioredis`）
- 运行环境：Node ≥ 18，ESM / CJS 均可

## 安装

```bash
npm i @cikian/captcha-client
# 生产环境用 Redis 存 ticket（ioredis 是可选 peer dependency）
npm i ioredis
```

## 快速开始

```ts
import { CaptchaClient, RedisTicketStore } from '@cikian/captcha-client';

const client = new CaptchaClient({
  serviceUrl: process.env.CAPTCHA_SERVICE_URL!, // 如 https://cap.cikian.cn
  appId: process.env.CAPTCHA_APP_ID!,           // 平台分配，如 ck-shop
  appSecret: process.env.CAPTCHA_APP_SECRET!,   // ≥ 32 字符，只放后端
  ticketStore: await RedisTicketStore.create({ url: process.env.REDIS_URL! }),
});

// 返回 { code, msg, data }，data 含 id、type 与图片数据
const challenge = await client.challenge('SLIDER');
await client.verify(challenge.data.id, trackData); // trackData 来自浏览器；失败抛 CaptchaClientError

// ip / userAgent 取自当前请求
const ticket = await client.issueTicket({ ip, userAgent });
const ok = await client.consumeTicket(ticket, { ip, userAgent }); // true 才执行业务
```

浏览器请求先到你的后端，再由 SDK 签名转发到验证码服务。使用下文适配器时，
verify 成功后会自动签发 ticket，无需手写两步。

## 配置项

| 选项 | 默认值 | 说明 |
|---|---|---|
| `serviceUrl` | 必填 | 验证码服务地址；`https://host` 或 `https://host/v1` 均可。仅 localhost/127.0.0.1/::1 允许 http |
| `appId` | 必填 | 平台分配，需匹配 `^[a-z0-9][a-z0-9_-]{2,31}$` |
| `appSecret` | 必填 | ≥ 32 字符，构造时立即校验；不要写进前端或仓库 |
| `timeoutMillis` | `3000` | 单次 HTTP 超时（毫秒），`0` 表示不限制；超时不重试 |
| `ticketTtlSeconds` | `120` | ticket 有效期（秒） |
| `ticketStore` | `MemoryTicketStore` | 票据存储；生产用 `RedisTicketStore`（仅开发用内存版） |
| `ticketBindUa` | `true` | 是否绑定 User-Agent；IP 绑定始终开启 |
| `ticketKeyPrefix` | `captcha:ticket` | 最终 key：`{prefix}:{appId}:{ticket}` |
| `fetch` / `now` / `nonceFactory` | 全局 fetch / `Date.now` / 32 位 UUID | 测试时注入用，一般不用改 |

`RedisTicketStore.create({ client })` 可复用已有 Redis 客户端（如 ioredis）；
传 `{ url }` 时由 SDK 动态加载 `ioredis` 建连。`client.close()` 会释放票据存储连接。

## 常见用法

### Express

```ts
import express from 'express';
import { createExpressRouter } from '@cikian/captcha-client';

const app = express();
app.use(express.json({ limit: '256kb' }));

const captcha = createExpressRouter({ client }); // 只接受 POST
app.post('/api/captcha/challenge', captcha.challenge);
app.post('/api/captcha/verify', captcha.verify);
```

### Nuxt / Nitro（h3）

```ts
// server/utils/captcha.ts
import * as h3 from 'h3';
import { createH3Handlers } from '@cikian/captcha-client';
export const handlers = createH3Handlers({ client, h3 });

// server/api/captcha/challenge.post.ts
export default defineEventHandler(handlers.challengeHandler);

// server/api/captcha/verify.post.ts
export default defineEventHandler(handlers.verifyHandler);
```

### 原生 Node / Fastify / Koa

```ts
import { createServer } from 'node:http';
import { createNodeHandler } from '@cikian/captcha-client';

const handler = createNodeHandler({ client }); // 自动路由两个路径，body 上限 256 KB
createServer((req, res) => void handler(req, res)).listen(3000);
```

### 业务接口消费 ticket

```ts
app.post('/api/auth/send-code', async (req, res) => {
  const ok = await client.consumeTicket(req.body.captchaTicket, {
    ip: req.ip,
    userAgent: req.headers['user-agent'],
  });
  if (!ok) return res.status(400).json({ code: 403, msg: '请先完成验证' });
  // 校验通过，继续发信/登录等业务
});
```

## 注意事项

- **fail-closed**：超时、网络错误、Redis 不可用都要按失败处理，禁止静默放行；
  `consumeTicket` 在存储异常时会抛 `CaptchaClientError`，请捕获后拒绝业务。
- **错误码**：失败抛 `CaptchaClientError`，`code` 为 4000/4001 时让用户重新验证，
  4010/4030/4290 分别对应签名、应用状态、配额问题（详见服务接口文档）。
- **一次性 ticket**：取出即删除，即使后续校验失败也不能复用；业务失败请让用户重新验证。
- **只放后端**：`appSecret` 通过环境变量注入，日志用 `error.toJSON()`（已脱敏，不含 secret/body/track）。
- **上下文一致**：ticket 绑定签发时的 IP 与 UA，签发和消费必须使用同一来源的 `ip`、`userAgent`。
- **代理场景**：默认不信任 `X-Forwarded-For`；Express 需自行设置 `trust proxy` 或传 `getClientIp`。
- **适配器边界**：challenge 只读取 `type`，verify 只转发 `{ id, data }`，其余字段一律忽略。
- 不内置限流，请在网关/应用层按 IP、用户、接口自行限流。

## 相关文档

- [SDK 契约文档 v1](../../../docs/接口文档/SDK契约文档-v1.md)：SDK 行为、ticket 语义、适配器要求
- [服务接口文档 v1](../../../docs/接口文档/服务接口文档-v1.md)：HMAC 签名、canonical、错误码
- [用户接入手册](../../../docs/接入与使用/用户接入手册.md)：Node 后端完整接入步骤
- 前端配合使用 [`@cikian/captcha-web`](../captcha-web/README.md)
