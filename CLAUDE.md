# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.
必须用中文回复我
## Project Overview

CikVerify is a Java-based behavioral CAPTCHA library supporting multiple verification types:
- **SLIDER**: Slide-to-fit puzzle captcha
- **ROTATE**: Rotation verification captcha
- **CONCAT**: Slide-to-restore captcha
- **WORD_IMAGE_CLICK**: Text-click verification captcha

The project is a multi-module Maven project with Java 8 compatibility for the core libraries.
Commercial SaaS layer: a customer portal (Vue 3) with email registration + online captcha gate,
self-service applications (system-generated appId/secret), plans/quotas, and an admin console
with users/plans/audit and batch background-image upload.

## Repository Layout

前后端分离，且两端内部按用途分类（**修改代码前先按此定位，不要假设模块在仓库根目录**）：

```text
backend/                     # Java：父 POM 为 backend/pom.xml，所有 Maven 命令在此执行
├── libraries/               # 发布到 Maven 私服：captcha、captcha-springboot-starter、captcha-client-spring-boot-starter
├── services/                # 独立部署的可执行 jar：captcha-server
└── demos/                   # 仅构建不发布：captcha-demo、captcha-showcase
frontend/
├── packages/                # pnpm workspace，发布到 npm：captcha-client、captcha-web
├── apps/                    # 独立部署的前端应用：captcha-admin-ui（管理端）、captcha-portal-ui（客户门户）
└── internal/                # 内部工程不发布：captcha-web-sdk（tac 静态资源源码）
deploy/                      # systemd / Nginx / env 示例
docs/                        # 中文分类文档：接口文档/、接入与使用/、部署与安全/、archive/（索引见 docs/文档索引.md）
data/                        # 本地运行期资源目录（gitignore）
```

## Build Commands

> 注意：父 POM 绑定了 `maven-gpg-plugin` 与发布插件。本机没有 GPG 密钥时，`install`/`deploy` 阶段会失败，需追加 `-Dgpg.skip=true`。

> 所有 Maven 命令都在 `backend/` 目录执行（父 POM 已移到 `backend/pom.xml`）。

```bash
# Build the entire project (skips tests by default)
cd backend
mvn clean install -Dgpg.skip=true

# Build without skipping tests
mvn clean install -DskipTests=false

# Build specific module（用 artifactId，避免依赖相对路径）
mvn -pl :captcha clean install
mvn -pl :captcha-server -am clean install -Dgpg.skip=true

# Package for deployment
mvn clean package

# Generate javadoc
mvn javadoc:javadoc
```

## Testing

```bash
# Run all tests（在 backend/ 下）
cd backend
mvn test

# Run tests for specific module
mvn -pl :captcha test
mvn -pl :captcha-server test

# Run a specific test class
mvn test -Dtest=TACBuilderTest

# Run a specific test method
mvn test -Dtest=TACBuilderTest#testMethod
```

## Project Structure

### Modules

路径以仓库根为基准；Maven 父 POM 在 `backend/pom.xml`。

1. **captcha** — `backend/libraries/captcha` (core module, Java 8 bytecode)
   - Core captcha generation and validation logic
   - Generator implementations for each captcha type
   - Resource management system
   - Cache and storage abstractions

2. **captcha-springboot-starter** — `backend/libraries/captcha-springboot-starter` (Java 8 bytecode)
   - Spring Boot auto-configuration
   - Redis integration via built-in **crydis** (no Spring Data Redis)
   - Configuration properties binding

3. **captcha-server** — `backend/services/captcha-server` (JDK 17 + Spring Boot 4.1)
   - Multi-tenant captcha service: HMAC auth, challenge/verify, quota
   - MySQL: apps/secrets/quotas/resources/plans/users/sessions/audit; Redis (crydis): challenge/nonce/quota counters
   - Admin API on a separate port (`/admin/v1`): apps, resources (single + batch upload), users, plans, audit
   - Customer portal API on the business port (`/portal/v1`): email-code registration/login, sessions,
     self-service apps, plans/quotas, usage, audit; online captcha proxy `/api/captcha/**`
   - Tests: unit + security negative + MySQL + local Redis 3.0 integration

4. **captcha-client-spring-boot-starter** — `backend/libraries/captcha-client-spring-boot-starter` (JDK 17 + Spring Boot 4.1)
   - Downstream Java SDK: signed client, auto-registered endpoints, one-time ticket
   - Ticket store: project's own Redis (via built-in crydis) or memory (dev only)
   - Config prefix: `ck.captcha`; Redis config prefix: `ck.crydis`

5. **captcha-demo** — `backend/demos/captcha-demo`
   - Local demo (port 8090): all captcha types (SLIDER/ROTATE/CONCAT/WORD_IMAGE_CLICK/POW) -> ticket -> business endpoint consumption

6. **captcha-showcase** — `backend/demos/captcha-showcase`
   - Online showcase (port 8091): one page demoing all 5 types against `https://cap.cikian.cn`; build only, not published

7. **captcha-web-sdk** — `frontend/internal/captcha-web-sdk` (internal, `private: true`, never published)
   - Frontend tac assets source (webpack); production build synced into `@cikian/captcha-web`
   - Consumers must depend on `@cikian/captcha-web`; frontend source is not shipped/modifiable

8. **captcha-admin-ui** — `frontend/apps/captcha-admin-ui`
   - Standalone Vue 3 admin console (independent deployment): apps, resources (single/batch upload),
     users, plans, audit, usage

9. **captcha-portal-ui** — `frontend/apps/captcha-portal-ui`
   - Standalone Vue 3 customer portal (independent domain): landing/online captcha trial, register/login,
     forgot password, console (apps/usage/docs/account/plan), terms & privacy
   - Uses published `@cikian/captcha-web` (official CDN assets), never the local workspace package

10. **frontend/packages/captcha-client**, **frontend/packages/captcha-web**
   - Publishable npm packages: Node SDK and browser wrapper (Vue 2/3 compatible)
   - Browser wrapper supports `locale`/`messages` i18n (zh-CN/en-US + host overrides)

## Core Architecture

### Key Components

**ImageCaptchaApplication** (cn.cikian.captcha.application.ImageCaptchaApplication)
- Main entry point for captcha operations
- Handles captcha generation via `generateCaptcha(type)`
- Handles validation via `matching(id, matchParam)`
- Manages lifecycle of generators, validators, and cache

**TACBuilder** (cn.cikian.captcha.application.TACBuilder)
- Builder pattern for constructing ImageCaptchaApplication
- Fluent API for configuration
- Key methods:
  - `addDefaultTemplate()`: Load built-in templates
  - `addResource(type, resource)`: Add background images
  - `addTemplate(type, resourceMap)`: Add custom templates
  - `addFont(resource)`: Add fonts for WORD_IMAGE_CLICK
  - `cached(size, waitTime, period, expireTime)`: Enable pre-generation cache
  - `setCacheStore(store)`: Set cache implementation (local or distributed)
  - `setResourceStore(store)`: Set resource storage
  - `setTransform(transform)`: Set image transformation (default: Base64)

### Generator Layer

**MultiImageCaptchaGenerator** (cn.cikian.captcha.generator.impl.MultiImageCaptchaGenerator)
- Delegates to specific generators based on captcha type
- Manages resource loading and image transformation

**Specific Generators**:
- `StandardSliderImageCaptchaGenerator`: Generates slider puzzles
- `StandardRotateImageCaptchaGenerator`: Generates rotation captchas
- `StandardConcatImageCaptchaGenerator`: Generates slide-to-restore captchas
- `StandardWordClickImageCaptchaGenerator`: Generates text-click captchas

**CacheImageCaptchaGenerator** (cn.cikian.captcha.generator.impl.CacheImageCaptchaGenerator)
- Wrapper that pre-generates captchas for improved performance
- Configurable cache size and refresh intervals

### Validator Layer

**ImageCaptchaValidator** (cn.cikian.captcha.validator.ImageCaptchaValidator)
- Interface for captcha validation logic
- Default implementation: `SimpleImageCaptchaValidator`

**BasicCaptchaTrackValidator** (cn.cikian.captcha.validator.impl.BasicCaptchaTrackValidator)
- Validates mouse/touch track data
- Checks for suspicious behavior patterns

### Resource Management

**ResourceStore** (cn.cikian.captcha.resource.ResourceStore)
- Abstraction for storing captcha resources (images, templates)
- Implementations:
  - `LocalMemoryResourceStore`: In-memory storage
  - Custom implementations for distributed scenarios

**ImageCaptchaResourceManager** (cn.cikian.captcha.resource.ImageCaptchaResourceManager)
- Manages resource loading and retrieval
- Default implementation: `DefaultImageCaptchaResourceManager`

**Resource** (cn.cikian.captcha.resource.common.model.dto.Resource)
- Represents a resource with type and location
- Types: "classpath", "file", "url"

### Cache Layer

**CacheStore** (cn.cikian.captcha.cache.CacheStore)
- Abstraction for caching captcha data
- Implementations:
  - `LocalCacheStore`: Local in-memory cache
  - Redis-based implementation in Spring Boot starter (`RedisCacheStore`, backed by built-in crydis)

### Image Transformation

**ImageTransform** (cn.cikian.captcha.generator.ImageTransform)
- Converts generated images to desired format
- Default: `Base64ImageTransform` (JPG for background, PNG for template)

### 客户门户（Customer Portal）

门户后端与验证码服务在同一个 `captcha-server` 进程内，路径 `/portal/v1/**`（业务端口 8088）：

- **注册/登录**：邮箱 + 6 位邮箱验证码；发送验证码前必须先消费线上人机验证 ticket
  （`captcha-client-spring-boot-starter` 代理 `https://cap.cikian.cn`，浏览器只访问同源 `/api/captcha/**`）。
- **会话**：HttpOnly Cookie `ck_portal_session`（SameSite=Lax），服务端只存 SHA-256 摘要；
  状态变更请求校验 Origin；登录失败计数/锁定/触发人机验证。
- **应用自助**：appId（前缀 + 8 位随机）与 secret（32B base64url）都由服务端生成；secret 只在
  创建/轮换响应返回一次；应用归属 `captcha_app.owner_user_id`，配额/类型来自套餐。
- **套餐**：`captcha_plan` + `captcha_plan_type` 由管理端维护；`PlanService` 在创建应用、修改套餐、
  调整用户套餐时同步应用配置。体验版默认 1 应用、SLIDER/ROTATE、30/60/5000。
- **审计**：`captcha_audit_log` + `AuditAction` 枚举（门户与管理动作统一），管理端可按动作/关键词/日期过滤。
- **测试注意**：集成测试通过 `application-test.yml` 使用 ticket-store=memory、假 app-secret，不访问线上服务；
  不真正发邮件（mock `PortalMailService` 或用测试专用验证码签发方法）。

## Configuration

### Non-Spring Projects

Use TACBuilder to configure:

```java
ImageCaptchaApplication app = TACBuilder.builder()
    .addDefaultTemplate()
    .addResource("SLIDER", new Resource("classpath", "path/to/image.jpg"))
    .cached(20, 5000, 2000, 120000L)
    .build();
```

### Spring Boot Projects

Configure via application.yml:

```yaml
captcha:
  prefix: captcha                    # Cache key prefix
  expire:
    default: 120000                  # Default expiration (ms)
    WORD_IMAGE_CLICK: 180000        # Type-specific expiration
  init-default-resource: false       # Load built-in resources
  local-cache-enabled: true          # Enable pre-generation cache
  local-cache-size: 20              # Cache size
  local-cache-wait-time: 5000       # Wait time on cache miss (ms)
  local-cache-period: 2000          # Cache refresh interval (ms)
  font-path:                        # Font files for WORD_IMAGE_CLICK
    - classpath:font/simhei.ttf
```

### Redis (crydis)

Redis access goes through **crydis 0.2.6**, shipped as a transitive dependency of the starter/SDK.
Do **not** add `spring-boot-starter-data-redis` / `spring-data-redis`; if a host app declares
`cn.cikian:crydis` itself, Maven nearest-wins reuses the host version.

```yaml
ck:
  crydis:
    enable: true
    host: ${REDIS_HOST:127.0.0.1}
    port: ${REDIS_PORT:6379}
    password: ${REDIS_PASSWORD:}
    database: ${REDIS_DB:0}
    timeout: 2000                   # ms
    max-active: 32                  # pool
    max-idle: 8
    min-idle: 2
    max-wait: 2000                  # ms
```

- Config precedence: `ck.crydis.*` > `spring.data.redis.*` (Boot 2.4+) > `spring.redis.*` (pre-2.4);
  a host-initialized crydis pool is reused as-is. Nothing configured → starter falls back to local cache.
- Explicit off switch: `captcha.redis.enabled=false`.
- No Lua (crydis has none): one-time consume = `GETSET` placeholder + `DEL`; quota/nonce = `INCR` + conditional
  `EXPIRE`; resource-pool removal = `LRANGE` + `DEL` + `RPUSH`; `keys` → `scan`.
- Redis 3.0 compatible: never use `GETDEL` or `SPOP count`; expiry precision is seconds (min 1s).

### 客户门户（SMTP / 线上验证码 / portal）

```yaml
spring:
  mail:
    host: ${MAIL_HOST:}
    port: ${MAIL_PORT:465}
    username: ${MAIL_USERNAME:}
    password: ${MAIL_PASSWORD:}
    protocol: smtps
  sql:
    init:
      encoding: UTF-8          # Windows 中文环境默认 GBK，种子 SQL 必须显式 UTF-8
  servlet:
    multipart:
      max-file-size: 5MB
      max-request-size: 60MB   # 管理端批量上传
ck:
  captcha:                     # 门户调用线上验证码服务
    service-url: ${CAPTCHA_ONLINE_SERVICE_URL:https://cap.cikian.cn}
    app-id: ${CAPTCHA_ONLINE_APP_ID}
    app-secret: ${CAPTCHA_ONLINE_APP_SECRET}
    ticket-store: redis        # 复用 ck.crydis 连接池
portal:
  public-base-url: ${PORTAL_PUBLIC_BASE_URL}
  origin-check: true
  cookie-secure: true
  email-code:
    secret: ${PORTAL_EMAIL_CODE_SECRET}   # >=32 字符，生产必须注入
```

- 门户配置前缀 `portal.*`；线上验证码应用身份只放环境变量，禁止写入前端/仓库默认值。
- 邮件只发送验证码（注册/重置），日志禁止输出验证码、密码、secret。
- 管理端资源批量上传：`POST /admin/v1/resources/batch`，单批 1~20 张、整批 ≤50MB，逐文件返回结果。

### 管理端登录（用户名 + 密码）

```yaml
captcha-server:
  admin:
    enabled: true
    username: ${CAPTCHA_ADMIN_USERNAME:}
    password: ${CAPTCHA_ADMIN_PASSWORD:}
    session-ttl-hours: ${CAPTCHA_ADMIN_SESSION_TTL_HOURS:12}
    login-max-attempts: ${CAPTCHA_ADMIN_LOGIN_MAX_ATTEMPTS:5}
    login-lock-minutes: ${CAPTCHA_ADMIN_LOGIN_LOCK_MINUTES:15}
    token: ${CAPTCHA_ADMIN_TOKEN:}   # 兼容自动化脚本，管理端 UI 不再使用
```

- 登录接口 `POST /admin/v1/auth/login` → 随机会话 token（Redis，默认 12h）；管理端 UI 存 sessionStorage，
  请求头 `X-Admin-Session`；`/auth/logout` 销毁会话；登录失败 5 次锁定 15 分钟。
- 旧静态 `X-Admin-Token` 仍被接受（自动化/旧部署），但管理端网页只用用户名密码。
- 账号密码只来自环境变量，禁止写入仓库默认值或前端。

## Important Constants

**CaptchaTypeConstant** (cn.cikian.captcha.common.constant.CaptchaTypeConstant)
- `SLIDER`: Slide-to-fit captcha
- `ROTATE`: Rotation captcha
- `CONCAT`: Slide-to-restore captcha
- `WORD_IMAGE_CLICK`: Text-click captcha

**ParamKeyEnum** (cn.cikian.captcha.generator.common.model.dto.ParamKeyEnum)
- `TOLERANT`: Configurable tolerance value for validation (added in recent commit)

## Key Data Flow

### Generation Flow
1. Client calls `ImageCaptchaApplication.generateCaptcha(type)`
2. `MultiImageCaptchaGenerator` selects appropriate generator
3. Generator loads resources via `ImageCaptchaResourceManager`
4. Generator creates captcha with random parameters
5. `ImageTransform` converts images to Base64 (or custom format)
6. Captcha data cached in `CacheStore` with unique ID
7. Returns `ImageCaptchaVO` with ID and image data

### Validation Flow
1. Client submits ID and track data via `matching(id, matchParam)`
2. Application retrieves cached captcha data by ID
3. `ImageCaptchaValidator` validates track against expected answer
4. `BasicCaptchaTrackValidator` checks track behavior patterns
5. Returns `ApiResponse` with success/failure status

## Extension Points

- **Custom Generators**: Implement `ImageCaptchaGenerator` interface
- **Custom Validators**: Implement `ImageCaptchaValidator` interface
- **Custom Cache**: Implement `CacheStore` (e.g., Redis, Memcached)
- **Custom Resources**: Implement `ResourceStore` for centralized resource management
- **Custom Transform**: Implement `ImageTransform` for different image formats
- **Interceptors**: Implement `CaptchaInterceptor` for pre/post processing

## Recent Changes

- **v1.1 商业化改造（客户门户 + 运营能力）**
  - 新增客户门户 `frontend/apps/captcha-portal-ui`（独立域名）：营销首页（含线上验证码体验）、邮箱注册/登录/找回密码、
    控制台（应用自助、用量、接入文档、账户安全、套餐）、用户协议/隐私政策；人机验证使用 npm 线上版
    `@cikian/captcha-web`（官方 CDN），不引入本地 workspace 包
  - `captcha-server` 新增门户 API `/portal/v1/**`：邮箱验证码、PBKDF2 密码、HttpOnly 会话、Origin 校验、
    登录风控、自助应用（appId/secret 系统生成、归属用户）、套餐策略、用量、审计
  - 新增 MySQL 表 `captcha_plan(_type)`、`captcha_user`、`captcha_email_code`、`captcha_session`、`captcha_audit_log`；
    `captcha_app` 增加 `app_name`、`owner_user_id`、`plan_code`；已有库执行 `db/migration-portal.sql`
  - 新增管理端「用户 / 套餐 / 审计」页面与接口；应用列表展示名称/归属/来源/套餐；管理动作写审计
  - 管理端登录改为**用户名 + 密码**（`CAPTCHA_ADMIN_USERNAME/PASSWORD`），登录换取 Redis 会话 token（`X-Admin-Session`，12h）；
    旧 `CAPTCHA_ADMIN_TOKEN` 仅保留给自动化脚本，管理端网页不再要求粘贴 Token
  - 管理端背景图支持**批量上传**（`POST /admin/v1/resources/batch`，单批 1~20 张、整批 ≤50MB，逐文件结果）
  - 门户发送验证码前必须消费线上机验证 ticket；邮件使用 `spring-boot-starter-mail`（465 SMTPS）
  - 部署改为业务 / 管理 / 门户三个独立域名；`deploy/nginx-captcha.conf`、`deploy/env.example` 已同步
  - 修复 Windows 中文环境 `spring.sql.init` 按 GBK 读取种子 SQL 导致中文乱码：显式 `encoding: UTF-8`
- `docs/` 重新整理：按用途分为 `接口文档/`、`接入与使用/`、`部署与安全/`、`archive/` 四个目录，文档全部改为中文文件名，
  新增 `docs/文档索引.md`；全仓文档链接、模块 README 与源码注释中的文档引用已同步更新
- 仓库结构调整为前后端分离：Java 模块移入 `backend/{libraries,services,demos}`（父 POM 在 `backend/pom.xml`），
  前端工程移入 `frontend/{packages,apps,internal}`；`deploy/`、`docs/`、`data/` 保留在根目录。
  相关构建命令、文档链接与 `sync-tac` 脚本路径已同步更新
- Rebranded to `cn.cikian` / `captcha*`, standardized file headers (author Cikian)
- Added multi-tenant `captcha-server` (HMAC, nonce replay protection, Redis `INCR` quota, separate admin port)
- Migrated applications/secrets/quotas/resources from YAML/state-file to MySQL (5.7)
- Added background image management: admin upload, local disk or Upyun OSS, MySQL records
- Added Java SDK (`captcha-client-spring-boot-starter`, config prefix `ck.captcha`) and npm packages
- Added local demo project (`captcha-demo`) and standalone Vue 3 admin console
- Frontend release is dependency-only: `captcha-web-sdk` is private; `@cikian/captcha-web` ships compiled/minified assets only and supports i18n (`locale`/`messages`)
- Deployment does **not** use Docker: executable jar + systemd + Nginx + static admin UI
- Migrated all Java Redis access from Spring Data Redis (StringRedisTemplate + Lua) to **crydis 0.2.6**:
  starter/SDK/server no longer need `spring-boot-starter-data-redis`; config `ck.crydis.*` (with
  `spring.data.redis.*` / `spring.redis.*` compatibility, `captcha.redis.enabled=false` to disable)
- Fixed tac UI details: POW panel no longer repeats the "安全验证" title inside the panel, and its
  success/failure tip is centered (the "正在验证中" placeholder is hidden while a tip shows);
  slider/rotate/concat progress fill width is `moveX + 40` so its rounded end sits under the knob
  instead of leaving a visible gap on the knob's left
- License: not specified yet (UNLICENSED)

## Documentation

文档按用途分目录，总入口：`docs/文档索引.md`

- 接口文档：`docs/接口文档/` — 服务接口文档-v1、管理接口文档-v1、用户端接口文档-v1、SDK契约文档-v1、签名测试向量
- 接入与使用：`docs/接入与使用/` — 用户接入手册、客户门户使用手册、使用与运维手册
- 部署与安全：`docs/部署与安全/` — 无Docker部署手册（三域名）、发布与部署手册、安全设计与运维清单
- 归档：`docs/archive/` — 归档说明、多项目验证码平台改造方案、早期用户接入指南
- Local run / build: `README.md`

## Local Development Notes

- Service/SDK/demo require **JDK 17**; core/starter keep `source/target 8` for compatibility.
- Build example: `cd backend && mvn -DskipTests=false -Dgpg.skip=true -Dmaven.javadoc.skip=true -Dmaven.source.skip=true clean install`
- MySQL 5.7+ local: `cik_captcha` (dev) / `cik_captcha_test` (tests); schema in `backend/services/captcha-server/src/main/resources/db/`.
- Local Redis: `127.0.0.1:6379`（已验证 3.0.504）；集成测试使用 `database=15` 并清空该库（`SCAN` + `DEL`，crydis 无 `FLUSHDB`），不要指向生产库。
- Local `.env`: `backend/services/captcha-server/.env` auto-loaded; production uses systemd EnvironmentFile and prod profile skips `.env`.
- 门户本地配置：`.env` 中 `MAIL_*`（465 SMTPS）、`CAPTCHA_ONLINE_APP_ID/SECRET`（线上 cap.cikian.cn 专用应用）、
  `PORTAL_EMAIL_CODE_SECRET`；本地 `PORTAL_ORIGIN_CHECK=false`、`PORTAL_COOKIE_SECURE=false`，生产必须 true。
- 门户前端：`cd frontend/apps/captcha-portal-ui && npm install && npm run dev`（5175，代理 `/portal`、`/api/captcha` 到 8088）。
- 本机 Windows 使用 JDK 17 构建/测试：`$env:JAVA_HOME='D:\Develop\jdk\jdk-17.0.14'`；默认 `java -version` 是 8。
- 集成测试要求本机 MySQL `cik_captcha_test` + Redis `database=15`；测试不会真正发邮件或调用线上验证码服务。
- 本地运行期资源目录仍是仓库根的 `data/`（`captcha-server` 默认 `local-dir: ./data/resources`，相对启动进程的工作目录）。
- No Docker in this project; do not add Dockerfiles/compose for deployment.
- Never log secrets, base64 images, or full track data.
