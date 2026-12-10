# captcha-client-spring-boot-starter

下游 Java（JDK 17 + Spring Boot 4）接入远程验证码服务的最小 SDK：自动完成 HMAC 签名、
代理 challenge/verify，并在 verify 成功后签发一次性 ticket。

## 安装（Maven 坐标）

仓库：`https://mvnrep.cikian.cn/repository/public/`（`id` 为 `CikianMaven`）。

```xml
<dependency>
  <groupId>cn.cikian</groupId>
  <artifactId>captcha-client-spring-boot-starter</artifactId>
  <version>1.0.0</version>
</dependency>
```

要求 JDK 17+、Spring Boot 4.x。SDK **内置 crydis**（传递依赖）访问 Redis，宿主不需要再引入 `spring-boot-starter-data-redis`；若宿主自己声明了 `cn.cikian:crydis`，按 Maven 就近原则使用宿主版本。

## 快速开始

`application.yml`（`app-id` / `app-secret` / `service-url` 由验证码平台分配）：

```yaml
ck:
  captcha:
    service-url: https://cap.example.com
    app-id: ck-shop
    app-secret: ${CAPTCHA_APP_SECRET}      # 至少 32 字符，只放环境变量
    ticket-store: redis                    # 生产必须 redis；memory 仅本地开发
  crydis:                                  # 项目自己的 Redis
    enable: true
    host: ${REDIS_HOST:127.0.0.1}
    port: ${REDIS_PORT:6379}
    password: ${REDIS_PASSWORD:}
    database: ${REDIS_DB:0}
    timeout: 2000
```

启动后自动注册两个同源接口（Servlet Web 应用），前端（`@cikian/captcha-web`）直接调用即可：

| 方法 | 默认路径 | 说明 |
|---|---|---|
| POST | `/api/captcha/challenge` | 代理 challenge，返回 `{code,msg,data}` |
| POST | `/api/captcha/verify` | 代理 verify；成功返回 `{code:200,msg:"OK",data:{ticket}}` |

业务接口拿到 ticket 后消费：

```java
@Service
public class MailService {
    private final CaptchaTicketService ticketService;
    public MailService(CaptchaTicketService ticketService) {
        this.ticketService = ticketService;
    }
    public void sendCode(String ticket, HttpServletRequest request) {
        if (!ticketService.consume(ticket, request)) {
            throw new IllegalStateException("请先完成验证");
        }
        // 消费成功后再执行业务（发信/注册/登录）
    }
}
```

## 配置

| 配置项 | 默认值 | 说明 |
|---|---|---|
| `ck.captcha.enabled` | `true` | 关闭时 SDK 不自动装配 |
| `ck.captcha.service-url` | 无（必填） | 验证码服务地址；必须 HTTPS（本地回环可用 `allow-insecure-http`） |
| `ck.captcha.app-id` | 无（必填） | 平台分配，`^[a-z0-9][a-z0-9_-]{2,31}$` |
| `ck.captcha.app-secret` | 无（必填） | ≥32 字符，只放后端/环境变量 |
| `ck.captcha.timeout-millis` | `3000` | 调用超时，取值 500~10000 |
| `ck.captcha.allow-insecure-http` | `false` | 允许 http，仅本地开发 |
| `ck.captcha.endpoints.challenge-path` | `/api/captcha/challenge` | 自动注册的 challenge 代理路径 |
| `ck.captcha.endpoints.verify-path` | `/api/captcha/verify` | 自动注册的 verify 代理路径 |
| `ck.captcha.ticket-store` | `redis` | `redis` 或 `memory`（memory 仅单机开发） |
| `ck.captcha.ticket-ttl-seconds` | `120` | ticket 有效期，取值 30~3600 |
| `ck.captcha.ticket-bind-ua` | `true` | ticket 绑定客户端 UA hash |
| `ck.captcha.trust-forwarded-for` | `false` | 仅在可信代理后、且代理已覆盖该头时开启 |

Redis 配置来源（优先级从高到低）：宿主已初始化 crydis → `ck.crydis.*` → `spring.data.redis.*` → `spring.redis.*`。`captcha.redis.enabled=false` 可强制不使用 Redis。`ticket-store: redis` 但一处 Redis 都没配时**启动失败**（fail-fast）。

## 关键用法

- **接口路径**：前端固定调用上面两个同源接口；改路径时同步改 `endpoints.*` 即可。
- **消费 ticket**：`consume(ticket, request)` 一次性消费，返回 `true/false`；
  `peek(ticket, request)` 只校验不消费（一般不建议复用）。
- **自定义接口**：注入 `CaptchaClient`，调用 `challenge(type, clientIp)` / `verify(id, data)`。
- **Spring Security**：放行验证码接口，例如
  `http.authorizeHttpRequests(a -> a.requestMatchers("/api/captcha/**").permitAll())`；
  启用 CSRF 时同步忽略这两个路径。
- **多实例**：`ticket-store: redis` 且所有实例连同一个 Redis，ticket 才能跨实例消费。

## 注意事项

- ticket 是**一次性**凭证，TTL 默认 120 秒且绑定客户端 IP（可加 UA）；消费失败一律拒绝业务。
- `appSecret` 只放后端和环境变量，禁止进入前端、Git、日志。
- `ticket-store: memory` 仅用于本地开发；生产必须 Redis，多实例必须共享同一 Redis。
- SDK 不重试、超时默认 3 秒；验证码服务不可用时返回 `5000`，业务侧按 fail-closed 拒绝。
- Redis 故障时消费返回 `false`（fail-closed）；Redis 过期精度为秒（ticket TTL 按秒设置，最小 1 秒）；下游接口仍应自行限制请求体大小（建议 ≤256KB）并做限流。

## 相关文档

- 完整接入流程：[用户接入手册](../../../docs/接入与使用/用户接入手册.md)
- SDK 行为约定：[SDK 契约文档 v1](../../../docs/接口文档/SDK契约文档-v1.md)
- 服务端 HTTP 契约：[服务接口文档 v1](../../../docs/接口文档/服务接口文档-v1.md)
- 本地自建验证码库：[captcha 核心库](../captcha/README.md) / [captcha-springboot-starter](../captcha-springboot-starter/README.md)
- 全部文档入口：[文档索引](../../../docs/文档索引.md)
