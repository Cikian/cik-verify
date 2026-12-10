# CikVerify 线上展示 Demo（captcha-showcase）

独立 Spring Boot 应用（端口 `8091`）：一个页面演示 5 种验证码，真实调用线上验证码服务 `https://cap.cikian.cn`（`appId=demo-app`），验证通过后签发一次性 ticket 并模拟提交业务接口。

## 前置条件

- JDK 17、Maven 3.9+
- 可访问 `https://cap.cikian.cn` 与页面资源 CDN `https://cdn.cap.cikian.cn`
- 线上 `demo-app` 已启用 5 种类型；`SLIDER` / `ROTATE` / `CONCAT` / `WORD_IMAGE_CLICK` 需至少一张背景图（`POW` 不需要）
- 若某个图片类型报 `5000 验证码生成失败`，先在管理端「资源」页上传对应类型或 `ALL` 类型背景图

## 启动

1. 构建（在 `backend/` 目录执行）：

```bash
cd backend
mvn -pl :captcha-showcase -am -DskipTests -Dgpg.skip=true -Dmaven.javadoc.skip=true -Dmaven.source.skip=true package
```

2. 启动（在仓库根目录执行）：

```bash
java -jar backend/demos/captcha-showcase/target/captcha-showcase-1.0.0.jar
```

3. 打开 <http://127.0.0.1:8091>；健康检查：

```bash
curl http://127.0.0.1:8091/actuator/health
```

## 页面怎么用

1. 在类型卡片中选择 `SLIDER`、`ROTATE`、`CONCAT`、`WORD_IMAGE_CLICK` 或 `POW`。
2. 点「开始验证」，弹窗从官方 CDN 加载验证码资源并真实出题。
3. 完成验证（`POW` 自动完成）；成功后页面自动把一次性 ticket 提交到 `/api/demo/send-code`。
4. 点「重放 ticket」，同一 ticket 再次提交应返回 `{"code":4000,"msg":"ticket 无效或已使用"}`。
5. 点「清空日志」可重置页面状态。

## 环境变量

| 变量 | 默认值 | 说明 |
|---|---|---|
| `SERVER_PORT` | `8091` | 监听端口 |
| `CAPTCHA_SERVICE_URL` | `https://cap.cikian.cn` | 验证码服务地址，必须是 HTTPS（`allow-insecure-http=false`） |
| `CAPTCHA_APP_ID` | `demo-app` | 演示应用 appId |
| `CAPTCHA_APP_SECRET` | Demo 专用 secret（见 `application.yml`） | 仅用于公开演示，不要复用到真实业务 |

## 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/captcha/challenge` | Java SDK 自动注册，HMAC 转发到线上 `/v1/challenge` |
| POST | `/api/captcha/verify` | Java SDK 自动注册；验证成功签发一次性 ticket |
| POST | `/api/demo/send-code` | 消费 ticket，成功返回「验证码已发送（演示）」，重复提交返回 `4000` |

## 常见问题

- 某类型打开报 `5000 验证码生成失败`：线上 `demo-app` 未启用该类型，或该类型没有可用背景图；在管理端「资源」页上传一张 `ALL` 类型图片后重试。
- 页面空白且控制台提示资源加载失败：检查能否访问 `https://cdn.cap.cikian.cn`，以及 Nginx CSP 是否放行该域名。
- 业务调用返回 `4010` / `4030`：检查 `CAPTCHA_APP_ID`、`CAPTCHA_APP_SECRET` 是否与线上应用一致，以及服务端时间是否准确。

## 部署要点

- 单进程同时提供页面与 `/api/**`，Nginx 全量反代到 `8091` 即可。
- 页面从 `https://cdn.cap.cikian.cn` 加载 tac 资源，CSP 需允许该域名；断网时验证码弹窗无法加载。
- Demo secret 会随仓库公开，被滥用时在管理端轮换 secret 并同步环境变量。
- 完整部署与安全要求见 [无 Docker 部署手册](../../../docs/部署与安全/无Docker部署手册.md)。

## 相关文档

- [本地全类型演示（captcha-demo）](../captcha-demo/README.md)
- [captcha-server README](../../services/captcha-server/README.md)
- [管理接口文档 v1](../../../docs/接口文档/管理接口文档-v1.md)
- [无 Docker 部署手册](../../../docs/部署与安全/无Docker部署手册.md)
- 总索引：[docs/文档索引.md](../../../docs/文档索引.md)
