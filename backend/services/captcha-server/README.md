# CikVerify 服务端（captcha-server）

多租户验证码服务：业务接口 `/v1/challenge`、`/v1/verify`（HMAC 签名 + 防重放），管理接口 `/admin/v1`（独立端口）。JDK 17 + Spring Boot 4.1；应用/密钥/资源记录存 MySQL，challenge/nonce/配额存 Redis（内置 crydis）。

## 前置条件

- JDK 17、Maven 3.9+
- MySQL 5.7+（utf8mb4）
- Redis ≥ 3.0 单实例（crydis 只使用基础命令，无 Lua）
- 端口：`8088` 业务、`8089` 管理（默认关闭）

## 快速开始

以下命令默认在仓库根目录执行。

### 1. 初始化数据库
```bash
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS cik_captcha DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
mysql -u root -p cik_captcha < backend/services/captcha-server/src/main/resources/db/schema.sql
mysql -u root -p cik_captcha < backend/services/captcha-server/src/main/resources/db/data.sql
```

`schema.sql` 建 `captcha_app`、`captcha_app_type`、`captcha_app_ip`、`captcha_resource`、`captcha_setting`；`data.sql` 写入示例应用 `demo-app` 与内置背景图。

### 2. 准备配置
```bash
cp backend/services/captcha-server/.env.example backend/services/captcha-server/.env
# 编辑 backend/services/captcha-server/.env：SPRING_DATASOURCE_*、REDIS_*、CAPTCHA_ADMIN_TOKEN
```

启动时自动查找并加载 `.env`（当前目录及 `services/captcha-server/`、`backend/services/captcha-server/`；已存在的环境变量优先，`prod` profile 跳过），也可用 `CAPTCHA_ENV_FILE` 指定文件。

### 3. 首次构建
```bash
cd backend
mvn -DskipTests -Dgpg.skip=true -Dmaven.javadoc.skip=true -Dmaven.source.skip=true clean install
```

### 4. 启动（在 `backend/` 目录）
```bash
mvn -pl :captcha-server -am -DskipTests -Dgpg.skip=true -Dmaven.javadoc.skip=true -Dmaven.source.skip=true package
java -jar services/captcha-server/target/captcha-server-1.0.0.jar
```

开发模式：

```bash
cd services/captcha-server
mvn spring-boot:run
```

### 5. 健康检查
```bash
curl http://127.0.0.1:8088/actuator/health
```

## 配置

| 配置项 / 环境变量 | 默认值 | 说明 |
|---|---|---|
| `SERVER_PORT` | `8088` | 业务端口 |
| `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | 本地 `cik_captcha` | MySQL 连接 |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` / `REDIS_DB` | `127.0.0.1` / `6379` / 空 / `0` | 注入 `ck.crydis.*`，Redis 访问由内置 crydis 提供 |
| `CAPTCHA_RESOURCE_LOCAL_DIR` | `./data/resources` | 本地上传目录（相对启动进程工作目录） |
| `CAPTCHA_RESOURCE_MAX_WIDTH` / `_MAX_HEIGHT` / `_JPEG_QUALITY` | `960` / `576` / `0.82` | 上传后等比缩小到的最大边与 JPEG 质量 |
| `CAPTCHA_ADMIN_ENABLED` / `_PORT` / `_BIND` | `false` / `8089` / `127.0.0.1` | 管理端口总开关、端口、绑定地址 |
| `CAPTCHA_ADMIN_TOKEN` / `_ALLOWED_IPS` | 空 | 管理请求头 `X-Admin-Token`（至少 32 位随机串）与 IP/CIDR 白名单 |
| `CAPTCHA_TRUSTED_PROXIES` | 空 | 可信代理 CIDR（经 Nginx 时配置） |
| `CK_OSS_*` | 关闭 | 又拍云 OSS；`CK_OSS_ENABLED=true` 且上传选 OSS 时必填 |

其它固定项见 `application.yml`：时间戳窗口 300 秒、nonce TTL 600 秒、请求体上限 256KB、轨迹点上限 2000；`captcha.local-cache-enabled` 本地为 `false`、`prod` profile 为 `true`。

## 端口与访问地址

- 业务接口：`http://127.0.0.1:8088/v1/...`
- 健康检查：`http://127.0.0.1:8088/actuator/health`
- 管理接口：`http://127.0.0.1:8089/admin/v1/...`（需 `CAPTCHA_ADMIN_ENABLED=true`）

管理端口默认关闭且只监听 `127.0.0.1`；业务端口上的 `/admin/**` 一律 404。

## 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/v1/challenge` | 按 `appId` 签发验证码挑战（HMAC 签名） |
| POST | `/v1/verify` | 校验轨迹并消费 challenge |
| GET | `/admin/v1/overview` | 管理端登录校验、服务状态 |
| GET/POST/PUT/DELETE | `/admin/v1/apps` | 应用、类型、配额、IP 白名单、Secret 轮换 |
| GET/POST/PUT/DELETE | `/admin/v1/resources` | 背景图上传、筛选、启停、预览、删除、OSS 缩略图后缀 |
| POST | `/admin/v1/reload` | 重载应用与资源池 |

管理界面见 [captcha-admin-ui README](../../../frontend/apps/captcha-admin-ui/README.md)：开启管理端口后用 `CAPTCHA_ADMIN_TOKEN` 登录。

## 部署要点

- 不使用 Docker：可执行 jar + systemd `EnvironmentFile` + Nginx + 静态管理端，详见 [无 Docker 部署手册](../../../docs/部署与安全/无Docker部署手册.md)。
- 生产不要用 `.env`；Token、数据库与 OSS 密钥只走环境变量，`openssl rand -base64 48` 生成 Token。
- Nginx 只把 `/v1/` 反代到 `8088`、`/admin/` 反代到 `8089`，管理面叠加 IP 白名单；示例见 [deploy/nginx-captcha.conf](../../../deploy/nginx-captcha.conf)。
- Redis 故障按 fail-closed 处理，多副本部署不要关闭 Redis；测试使用 MySQL `cik_captcha_test` 与 Redis `database=15`（会清空该库，勿指向生产）。
- 已有库升级资源设置：`mysql -u cik_captcha -p cik_captcha < backend/services/captcha-server/src/main/resources/db/migration-resource-settings.sql`。

## 相关文档

- [服务接口文档 v1](../../../docs/接口文档/服务接口文档-v1.md)
- [管理接口文档 v1](../../../docs/接口文档/管理接口文档-v1.md)
- [使用与运维手册](../../../docs/接入与使用/使用与运维手册.md)
- [无 Docker 部署手册](../../../docs/部署与安全/无Docker部署手册.md)
- [Java SDK（captcha-client-spring-boot-starter）](../../libraries/captcha-client-spring-boot-starter/README.md)
- 总索引：[docs/文档索引.md](../../../docs/文档索引.md)
