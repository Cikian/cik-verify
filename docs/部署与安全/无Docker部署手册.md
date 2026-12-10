# CikVerify 无 Docker 部署手册（服务端 + 管理端 + 客户门户）

> 生产不使用 Docker。覆盖：JDK/MySQL/Redis/SMTP 准备、数据库初始化与升级、构建、配置、systemd、Nginx（业务/管理/门户三个独立域名）、前端部署、升级回滚与安全加固。
> 发布 npm 包/私服 Maven 依赖的完整流程见 [发布与部署手册](发布与部署手册.md)。

## 1. 运行环境

| 组件 | 要求 |
|---|---|
| JDK | **17**（Spring Boot 4.1；不要用 JDK 8 启动服务端） |
| 应用服务器 | 无需外部 Tomcat，`captcha-server` 为可执行 jar（内置 Tomcat） |
| MySQL | **5.7 及以上**（已在 5.7.26 验证），utf8mb4 |
| Redis | **单实例**，≥ 3.0（已验证 3.0.504；通过内置 crydis 访问，不使用 Lua / `GETDEL`） |
| SMTP | 客户门户邮箱验证码；465 端口 SMTPS（示例为 cikian.cn） |
| 线上验证码服务 | 门户注册/找回密码的“发送验证码前人机验证”调用 `https://cap.cikian.cn`，需专用 appId/appSecret |
| 操作系统 | Linux（systemd）；Windows 仅本地开发 |
| 反向代理 | Nginx（TLS 终止 + 同源反代） |
| 管理端 | 独立 Vue 静态站点（`frontend/apps/captcha-admin-ui/dist`） |
| 客户门户 | 独立 Vue 静态站点（`frontend/apps/captcha-portal-ui/dist`） |

- 应用、密钥、配额、背景图、客户账号、套餐、审计都存 **MySQL**。
- 验证码挑战、nonce、配额计数、门户 ticket 存 **Redis**。
- 门户会话与邮箱验证码存在 MySQL（只存 token/验证码摘要）。
- 下游项目的 ticket 存**下游自己的 Redis**，验证码服务不保存用户业务数据。

## 2. 构建（开发机/CI）

```bash
export JAVA_HOME=/path/to/jdk-17
cd backend
mvn -DskipTests -Dgpg.skip=true -Dmaven.javadoc.skip=true -Dmaven.source.skip=true clean package

cd ../frontend/apps/captcha-admin-ui && npm ci && npm run build
cd ../captcha-portal-ui && npm ci && npm run build
```

产物：

```
backend/services/captcha-server/target/captcha-server-1.0.0.jar
backend/demos/captcha-demo/target/captcha-demo-1.0.0.jar          # 可选，本地演示
frontend/apps/captcha-admin-ui/dist/                             # 管理端静态文件
frontend/apps/captcha-portal-ui/dist/                            # 客户门户静态文件
backend/services/captcha-server/src/main/resources/db/schema.sql  # 全新安装表结构
backend/services/captcha-server/src/main/resources/db/data.sql    # 示例数据/内置套餐
backend/services/captcha-server/src/main/resources/db/migration-portal.sql       # 老库升级：客户门户
backend/services/captcha-server/src/main/resources/db/migration-resource-settings.sql  # 老库升级：OSS 设置
```

## 3. 目录规划（示例）

```
/opt/captcha-server/
├── captcha-server-1.0.0.jar
├── data/resources/           # 本地上传的验证码背景图（服务账号可写）
├── config/                   # 可选：覆盖 application.yml
├── logs/
└── env                       # 环境变量文件（权限 600）

/usr/share/nginx/captcha-admin/
/usr/share/nginx/captcha-portal/
```

## 4. 数据库初始化与升级

### 4.1 全新安装

```bash
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS cik_captcha DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
mysql -u root -p -e "CREATE USER IF NOT EXISTS 'cik_captcha'@'127.0.0.1' IDENTIFIED BY '强密码';"
mysql -u root -p -e "GRANT ALL PRIVILEGES ON cik_captcha.* TO 'cik_captcha'@'127.0.0.1'; FLUSH PRIVILEGES;"

mysql -u cik_captcha -p cik_captcha < backend/services/captcha-server/src/main/resources/db/schema.sql
mysql -u cik_captcha -p cik_captcha < backend/services/captcha-server/src/main/resources/db/data.sql
```

### 4.2 已有库升级（重要）

```bash
# 1) 客户门户：captcha_app 归属列 + 用户/套餐/验证码/会话/审计表
mysql -u cik_captcha -p cik_captcha < \
  backend/services/captcha-server/src/main/resources/db/migration-portal.sql

# 2) 若尚未执行过 OSS 设置迁移
mysql -u cik_captcha -p cik_captcha < \
  backend/services/captcha-server/src/main/resources/db/migration-resource-settings.sql
```

`migration-portal.sql` 只执行一次；重复执行时 `ALTER TABLE` 会提示列已存在，可忽略。升级后登录管理端检查「套餐」页配置是否符合预期。

### 4.3 表说明

| 表 | 作用 |
|---|---|
| `captcha_app` | 应用、secret、配额、默认类型、启用状态、名称、归属用户、套餐 |
| `captcha_app_type` | 应用允许的验证码类型 |
| `captcha_app_ip` | 应用级 IP/CIDR 白名单 |
| `captcha_resource` | 背景图：类型、存储方式、本地路径/OSS 地址、尺寸、标签、启停 |
| `captcha_plan` / `captcha_plan_type` | 套餐：应用数上限、可用类型、配额、TTL、启停 |
| `captcha_user` | 客户账号：邮箱、密码摘要、套餐、状态、登录风控 |
| `captcha_email_code` | 邮箱验证码摘要、有效期、尝试次数、请求 IP |
| `captcha_session` | 门户会话 token 摘要、有效期、IP/UA |
| `captcha_audit_log` | 操作审计（用户/管理员动作） |

> secret 在 MySQL 中明文保存，请限制数据库账号权限与网络访问；建议定期备份并轮换。

## 5. 环境变量（`/opt/captcha-server/env`，权限 600）

完整模板见 `deploy/env.example`，最小集合：

```bash
SERVER_PORT=8088
# 可选：只监听本机，由 Nginx 反代
# SERVER_ADDRESS=127.0.0.1
SPRING_DATASOURCE_URL=jdbc:mysql://127.0.0.1:3306/cik_captcha?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true
SPRING_DATASOURCE_USERNAME=cik_captcha
SPRING_DATASOURCE_PASSWORD=强密码

REDIS_HOST=127.0.0.1
REDIS_PORT=6379
REDIS_PASSWORD=change-me
REDIS_DB=0
CAPTCHA_TRUSTED_PROXIES=127.0.0.1/32

CAPTCHA_RESOURCE_LOCAL_DIR=/opt/captcha-server/data/resources

CAPTCHA_ADMIN_ENABLED=true
CAPTCHA_ADMIN_PORT=8089
CAPTCHA_ADMIN_BIND=127.0.0.1
# 管理端网页登录：用户名 + 密码（至少 8 位，生产必须修改）
CAPTCHA_ADMIN_USERNAME=admin
CAPTCHA_ADMIN_PASSWORD=请替换为强密码
CAPTCHA_ADMIN_SESSION_TTL_HOURS=12
CAPTCHA_ADMIN_LOGIN_MAX_ATTEMPTS=5
CAPTCHA_ADMIN_LOGIN_LOCK_MINUTES=15
# 可选：兼容旧自动化脚本的静态 Token（管理端 UI 不再使用）
CAPTCHA_ADMIN_TOKEN=
CAPTCHA_ADMIN_ALLOWED_IPS=127.0.0.1/32,10.0.0.0/8

# 可选：又拍云对象存储
CK_OSS_ENABLED=false
CK_OSS_PROVIDER=UPYUN
CK_OSS_ENDPOINT=https://your-cdn.example.com/
CK_OSS_BUCKET=your-service-name
CK_OSS_ACCESS_KEY=your-operator
CK_OSS_SECRET_KEY=your-password
CK_OSS_URL_PREFIX=https://your-cdn.example.com/
CK_OSS_OBJECT_DIR_PREFIX=ck-captcha

# ---------------- 客户门户 ----------------
MAIL_HOST=cikian.cn
MAIL_PORT=465
MAIL_USERNAME=noreply@cikian.cn
MAIL_PASSWORD=邮箱密码或授权码

CAPTCHA_ONLINE_SERVICE_URL=https://cap.cikian.cn
CAPTCHA_ONLINE_APP_ID=线上应用 appId
CAPTCHA_ONLINE_APP_SECRET=线上应用 appSecret
PORTAL_CAPTCHA_TICKET_STORE=redis
PORTAL_CAPTCHA_TRUST_FORWARDED_FOR=true

PORTAL_PUBLIC_BASE_URL=https://portal.example.com
PORTAL_ALLOWED_ORIGINS=https://portal.example.com
PORTAL_ORIGIN_CHECK=true
PORTAL_COOKIE_SECURE=true
PORTAL_DEFAULT_PLAN_CODE=TRIAL
PORTAL_REGISTRATION_ENABLED=true
PORTAL_SESSION_TTL_HOURS=168
PORTAL_SUPPORT_EMAIL=noreply@cikian.cn
PORTAL_EMAIL_CODE_SECRET=至少32位随机串
PORTAL_MAIL_FROM_NAME=CikVerify
PORTAL_MAIL_FROM_ADDRESS=noreply@cikian.cn
PORTAL_MAIL_REPLY_TO=noreply@cikian.cn
# SMTP 健康检查默认关闭（发信失败由门户错误码表达，避免健康检查误判整机不可用）
MAIL_HEALTH_ENABLED=false
```

生成随机串：

```bash
openssl rand -base64 48
```

> **门户安全项**：生产必须 `PORTAL_ORIGIN_CHECK=true`、`PORTAL_COOKIE_SECURE=true`、`PORTAL_PUBLIC_BASE_URL` 与实际门户域名一致；`PORTAL_EMAIL_CODE_SECRET` 与数据库密码、Admin Token 分开生成。

## 6. 应用配置覆盖（可选）

```yaml
ck:
  crydis:
    enable: true
    host: ${REDIS_HOST:127.0.0.1}
    port: ${REDIS_PORT:6379}
    password: ${REDIS_PASSWORD:}
    database: ${REDIS_DB:0}
    timeout: 2000
    max-active: 32
    max-idle: 8
    min-idle: 2
    max-wait: 2000
  captcha:
    service-url: ${CAPTCHA_ONLINE_SERVICE_URL:https://cap.cikian.cn}
    app-id: ${CAPTCHA_ONLINE_APP_ID}
    app-secret: ${CAPTCHA_ONLINE_APP_SECRET}
    ticket-store: redis          # 复用同一 Redis
    ticket-bind-ua: true
spring:
  mail:
    host: ${MAIL_HOST}
    port: ${MAIL_PORT:465}
    username: ${MAIL_USERNAME}
    password: ${MAIL_PASSWORD}
    protocol: smtps
  servlet:
    multipart:
      max-file-size: 5MB
      max-request-size: 60MB     # 批量上传背景图
portal:
  public-base-url: ${PORTAL_PUBLIC_BASE_URL}
  origin-check: true
  cookie-secure: true
  email-code:
    secret: ${PORTAL_EMAIL_CODE_SECRET}
captcha:
  local-cache-enabled: true
  local-cache-size: 50
captcha-server:
  resource-storage:
    local-dir: ${CAPTCHA_RESOURCE_LOCAL_DIR:./data/resources}
    max-upload-bytes: 5242880
    max-width: 960
    max-height: 576
    jpeg-quality: 0.82
```

> 服务端已内置 crydis，**不需要**额外引入 `spring-boot-starter-data-redis`。
> 启动时加 `--spring.profiles.active=prod` 使用 `application-prod.yml`；生产不要使用 `.env`（prod 会跳过）。

## 7. 背景图管理（支持批量上传）

所有图片由验证码服务统一管理：

- 管理端「资源」页支持**单张或批量上传**：JPG/PNG，单张 ≤5MB，单批最多 20 张、整批 ≤50MB，建议 600×360。
- 批量上传逐张返回结果，单张失败不影响其它文件，可在 UI 中重试失败项。
- 存储可选 **本地**（`CAPTCHA_RESOURCE_LOCAL_DIR`）或 **又拍云 OSS**。
- 无论哪种方式，MySQL `captcha_resource` 都有记录；管理端可预览、启停、删除。
- 本地文件由服务账号读写，不要手工放入目录（手工放文件没有数据库记录，不会被加载）。

## 8. systemd

```bash
sudo useradd -r -s /sbin/nologin captcha
sudo mkdir -p /opt/captcha-server/{config,logs,data/resources}
sudo chown -R captcha:captcha /opt/captcha-server
sudo cp deploy/captcha-server.service /etc/systemd/system/
sudo cp /path/to/captcha-server-1.0.0.jar /opt/captcha-server/
sudo systemctl daemon-reload
sudo systemctl enable --now captcha-server
```

健康检查：

```bash
curl -fsS http://127.0.0.1:8088/actuator/health
```

## 9. Nginx（三个独立域名）

参考 `deploy/nginx-captcha.conf`：

- **业务域名**（`captcha.example.com`）：只反代 `/v1/` 到 `8088`，不要反代 `/admin/` 或 `/portal/`。
- **管理域名**（`admin.captcha.example.com`）：静态管理端 + `/admin/` 反代到 `8089`；叠加 IP 白名单；`client_max_body_size 60m`（批量上传）。
  管理端使用 `.env` 中的用户名密码登录（会话默认 12 小时，可配置）。
- **门户域名**（`portal.example.com`）：静态门户 + `/portal/` 与 `/api/captcha/` 反代到 `8088`。
- 门户 CSP 必须放行官方验证码 CDN：`script-src/style-src https://cdn.cap.cikian.cn`、`connect-src 'self' https://cdn.cap.cikian.cn`。
- 门户的 `/portal/` 与 `/api/captcha/` 反代必须用 `proxy_set_header X-Forwarded-For $remote_addr;` **覆盖**客户端传入的 XFF（不要用 `$proxy_add_x_forwarded_for` 追加）：
  ticket 绑定客户端 IP，取的是 XFF 最左值；追加会让攻击者用伪造 XFF 绕过绑定。覆盖后 `PORTAL_CAPTCHA_TRUST_FORWARDED_FOR=true` 才安全。
- 三个域名都只暴露 TLS；`8088/8089` 只监听 `127.0.0.1` 或内网（可设 `SERVER_ADDRESS=127.0.0.1` 并用防火墙兜底）。
- 经 Nginx 后，服务端看到的 `remoteAddr` 是 Nginx 地址：在 `CAPTCHA_TRUSTED_PROXIES` 中加入 Nginx 地址并正确传递 `X-Forwarded-For`；门户需 `PORTAL_CAPTCHA_TRUST_FORWARDED_FOR=true`。

## 10. 管理端部署

```bash
cd frontend/apps/captcha-admin-ui
npm ci
VITE_ADMIN_API_BASE=/admin/v1 npm run build
sudo rsync -a --delete dist/ /usr/share/nginx/captcha-admin/
```

开发联调：`VITE_USE_MOCK=false VITE_ADMIN_PROXY_TARGET=http://127.0.0.1:8089 npm run dev`。

## 11. 客户门户部署

```bash
cd frontend/apps/captcha-portal-ui
npm ci
npm run build
sudo rsync -a --delete dist/ /usr/share/nginx/captcha-portal/
```

门户依赖：

1. **线上验证码应用**：在 cap.cikian.cn 创建专用应用（如 `userclient_261019`），把 appId/appSecret 写入 `CAPTCHA_ONLINE_APP_ID/SECRET`。该应用建议把配额留给注册流量，不要与下游业务应用混用。
2. **SMTP**：确认 465 端口可从服务器访问；先在服务器上验证发信（可临时用管理端或应用日志确认）。常见失败：`535 Authentication failed`（账号/授权码错误）、连接超时（防火墙/端口）。
3. **协议与隐私页**：门户内置 `/terms`、`/privacy` 占位文案，上线前替换为法务确认版本。
4. **注册联调**：打开门户 → 发送验证码 → 完成线上验证码 → 收邮件 → 注册 → 创建应用 → 复制 secret。

门户 API 与验证码代理都走同源，不需要 CORS；Cookie 为 HttpOnly，域名是门户域名。

## 12. 升级与回滚

```bash
# 备份数据库 + 本地资源
mysqldump -u cik_captcha -p cik_captcha > /opt/captcha-server/backup/cik_captcha-$(date +%F).sql
tar czf /opt/captcha-server/backup/resources-$(date +%F).tgz -C /opt/captcha-server data/resources

# 老库升级（仅首次从旧版本升级时需要）
mysql -u cik_captcha -p cik_captcha < backend/services/captcha-server/src/main/resources/db/migration-portal.sql

systemctl stop captcha-server
cp captcha-server-1.0.0.jar /opt/captcha-server/
ln -sfn /opt/captcha-server/captcha-server-1.0.0.jar /opt/captcha-server/app.jar
systemctl start captcha-server
curl -fsS http://127.0.0.1:8088/actuator/health

# 前端同步更新
sudo rsync -a --delete frontend/apps/captcha-admin-ui/dist/ /usr/share/nginx/captcha-admin/
sudo rsync -a --delete frontend/apps/captcha-portal-ui/dist/ /usr/share/nginx/captcha-portal/
```

回滚：切回旧 jar + 恢复数据库备份；应用/密钥/资源/用户都在 MySQL 中，不依赖 jar。门户静态文件可回到上一版本目录。

## 13. 故障排查

| 现象 | 排查 |
|---|---|
| 启动失败：`Communications link failure` | MySQL 地址/账号/密码/防火墙；`SPRING_DATASOURCE_*` |
| 启动失败：`Table 'cik_captcha.captcha_app' doesn't exist` | 未执行 `schema.sql` |
| 启动失败：`Table 'cik_captcha.captcha_plan' doesn't exist` | 老库未执行 `migration-portal.sql` |
| 启动失败：`ck.captcha.app-secret 长度必须 >= 32` | `CAPTCHA_ONLINE_APP_SECRET` 未配置或过短 |
| 启动失败：应用配置校验错误 | 查 `captcha_app` 的 appId/secret/配额/CIDR |
| 管理端 4011 | Token 不一致 |
| 管理端 4031 | IP 白名单不匹配 |
| 管理 API 404 | 请求打到 8088 业务端口 |
| 资源列表为空 | `captcha_resource` 无记录；在管理端上传 |
| OSS 上传失败 | `CK_OSS_*` 配置、操作员权限、Service 名 |
| challenge 4030 | 应用被禁用或 `allowedIps` 不匹配 |
| challenge 4010 | 签名/时间戳/nonce 错误；检查 NTP |
| 4290 / 4291 | 配额或发送频率超限；看 `Retry-After` |
| 5000 且 Redis 异常 | Redis 不可用（fail-closed） |
| 门户注册提示“人机验证已失效”（4105） | ticket 过期/已用/IP/UA 变化；重新验证 |
| 门户收不到验证码 | SMTP 配置、垃圾邮件、当日发送上限、日志中 `mail` 错误 |
| 门户 4012 | 会话过期或 Cookie 未带上（域名/HTTPS/Secure 配置不一致） |
| 门户 4032 | Origin 校验失败；检查 `PORTAL_ALLOWED_ORIGINS` 与实际域名 |
| 批量上传 413 | 单个文件 >50MB 或整批 >60MB（容器上限）；业务上限为单张 5MB、整批 50MB |
| 批量上传单个 >5MB | 已放宽容器上限，服务层逐文件返回失败；如仍整包 500/413，检查 Nginx `client_max_body_size` |

## 14. 安全检查清单

- [ ] 服务端只部署 JDK 17，jar 权限最小化
- [ ] MySQL 仅内网、专用账号、强密码、定期备份
- [ ] Redis 绑定内网、密码/ACL、仅应用机访问
- [ ] 业务/管理/门户端口均不直接暴露公网，只经 Nginx TLS
- [ ] 管理端默认关闭；开启后绑定内网 + IP 白名单 + 强用户名密码（`CAPTCHA_ADMIN_USERNAME/PASSWORD`）
- [ ] 管理端与 API 同源，CSP/HSTS 已开启
- [ ] 门户 `PORTAL_ORIGIN_CHECK=true`、`PORTAL_COOKIE_SECURE=true`，Cookie 仅走 HTTPS
- [ ] 门户 SMTP 使用专用发件账号/授权码，密码只进环境变量
- [ ] 线上验证码 appSecret 只出现在服务端环境变量，浏览器仅访问同源代理
- [ ] `PORTAL_EMAIL_CODE_SECRET`、管理端密码、数据库密码互相独立
- [ ] 本地资源目录仅服务账号可读写；OSS 密钥只进环境变量
- [ ] 服务器 NTP 正常（时间戳窗口 300s）
- [ ] 日志不落 secret/密码/验证码/图片/track
- [ ] 定期通过管理端轮换 secret（旧值自动保留 7 天）
- [ ] 监控 `/actuator/health`、错误码分布、Redis/MySQL/SMTP 可用性
