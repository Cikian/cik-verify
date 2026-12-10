# CikVerify 本地全类型演示（captcha-demo）

独立 Spring Boot 应用（端口 `8090`）：在浏览器里完整走一遍 5 种验证码 → Java SDK 签发一次性 ticket → 业务接口消费 ticket。演示项目真实调用本机 `captcha-server`，自身不需要 MySQL/Redis。

## 前置条件

- JDK 17、Maven 3.9+
- 已启动 [captcha-server](../../services/captcha-server/README.md)，默认 `http://127.0.0.1:8088`
- MySQL 中 `demo-app` 已启用且允许 5 种类型（执行 `data.sql` 即包含），secret 与演示配置一致
- 文字点选所需字体由服务端默认配置提供，无需额外准备

## 启动

1. 先启动服务端（业务 `8088`、管理 `8089`），步骤见 [captcha-server README](../../services/captcha-server/README.md)。
2. 构建（在 `backend/` 目录执行）：

```bash
cd backend
mvn -pl :captcha-demo -am -DskipTests -Dgpg.skip=true -Dmaven.javadoc.skip=true -Dmaven.source.skip=true package
```

3. 启动（在仓库根目录执行）：

```bash
java -jar backend/demos/captcha-demo/target/captcha-demo-1.0.0.jar
```

开发时也可在模块目录直接运行：

```bash
cd backend/demos/captcha-demo
mvn spring-boot:run
```

打开 <http://127.0.0.1:8090>。

## 页面怎么用

1. 选择验证码类型：`SLIDER` 滑动拼图、`ROTATE` 旋转验证、`CONCAT` 滑动还原、`WORD_IMAGE_CLICK` 文字点选、`POW` 工作量证明。
2. 手机号已预填（仅演示，不会真的发送）；点「发送验证码」，弹出真实验证码。
3. 完成验证（`POW` 自动完成）；成功后页面自动把 ticket 提交到 `/api/demo/send-code`，并显示一次性 ticket 与接口响应。
4. 点「用同一 ticket 重放（应失败）」，应返回 `{"code":4000,"msg":"ticket 无效或已使用"}`。
5. 点「清空」清理状态日志；关闭验证码窗口（× / ESC / 点击遮罩）会取消本次验证。

ticket 有效期 120 秒，绑定签发时的客户端 IP + User-Agent；换浏览器或工具（如 Postman）消费会因 IP/UA 不一致返回 `4000`。

## 环境变量

| 变量 | 默认值 | 说明 |
|---|---|---|
| `CAPTCHA_SERVICE_URL` | `http://127.0.0.1:8088` | `captcha-server` 地址 |
| `CAPTCHA_APP_SECRET` | `dev-only-change-me-0123456789abcdef` | 必须与 MySQL `captcha_app` 中 `demo-app` 的 secret 一致 |
| `SERVER_PORT` | `8090` | 可选，覆盖监听端口 |

```bash
# Windows PowerShell
$env:CAPTCHA_SERVICE_URL='http://127.0.0.1:18088'
java -jar backend/demos/captcha-demo/target/captcha-demo-1.0.0.jar

# Linux / macOS
CAPTCHA_SERVICE_URL=http://127.0.0.1:18088 java -jar backend/demos/captcha-demo/target/captcha-demo-1.0.0.jar
```

## 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/captcha/challenge` | Java SDK 自动注册，HMAC 转发到服务端 `/v1/challenge` |
| POST | `/api/captcha/verify` | Java SDK 自动注册；验证成功签发一次性 ticket |
| POST | `/api/demo/send-code` | 演示业务接口，消费 ticket 后返回「验证码已发送（演示）」 |

## 注意

`ticket-store=memory`、`allow-insecure-http=true` 与默认 secret 均为本地开发配置，禁止用于生产；生产需改用 `ticket-store=redis` 与 HTTPS。

## 相关文档

- [captcha-server README](../../services/captcha-server/README.md)
- [Java SDK README](../../libraries/captcha-client-spring-boot-starter/README.md)
- [服务接口文档 v1](../../../docs/接口文档/服务接口文档-v1.md)
- [线上展示 Demo（captcha-showcase）](../captcha-showcase/README.md)
