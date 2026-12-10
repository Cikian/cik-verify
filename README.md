# CikVerify

行为验证码（SLIDER 滑动拼图 / ROTATE 旋转 / CONCAT 滑动还原 / WORD_IMAGE_CLICK 文字点选 / POW 工作量证明）。
服务端统一出题与判题，提供 **Java、Node、浏览器** 三端 SDK，支持多租户、配额与客户自助门户。

## 选择接入方式

| 你要做的事 | 使用的包 / 应用 | 说明 |
|---|---|---|
| 注册账号、创建应用、拿 appId/secret | **客户门户** `frontend/apps/captcha-portal-ui` | 邮箱注册 + 人机验证；体验版可自助创建 1 个应用 |
| 浏览器 / 前端接入 | `@cikian/captcha-web` | 框架无关，支持原生 JS / Vue 2 / Vue 3 / Nuxt |
| Node 后端（BFF） | `@cikian/captcha-client` | HMAC 签名、challenge/verify 代理、一次性 ticket |
| Java 后端 | `captcha-client-spring-boot-starter` | 自动注册代理接口 + ticket 签发/消费 |
| 自己部署验证码服务 | `captcha-server` | 可执行 jar + MySQL + Redis |
| 只想要 Java 图片验证码库 | `captcha` / `captcha-springboot-starter` | 无需部署服务端，本地生成/校验 |
| 运营管理 | 管理控制台 `frontend/apps/captcha-admin-ui` | 应用/密钥/配额/背景图批量上传/客户用户/套餐/审计 |

> 接入前先准备 `appId` / `appSecret`：在客户门户自助创建（体验版），或在管理端创建应用后分配。

## 最小接入示例

### 1. 前端（浏览器）

```bash
npm i @cikian/captcha-web
```

```js
import { createCaptcha } from '@cikian/captcha-web'

const captcha = createCaptcha()       // 默认请求 /api/captcha/challenge、/api/captcha/verify
const ticket = await captcha.open()   // 用户完成验证后返回一次性 ticket
```

> `challenge` / `verify` 由你的后端代理，`appSecret` 只能放在服务端。
> 详见 [浏览器封装 README](frontend/packages/captcha-web/README.md)。

### 2. Node 后端（BFF）

```bash
npm i @cikian/captcha-client ioredis
```

```js
import { CaptchaClient } from '@cikian/captcha-client'

const client = new CaptchaClient({
  serviceUrl: 'https://cap.example.com',
  appId: process.env.CAPTCHA_APP_ID,
  appSecret: process.env.CAPTCHA_APP_SECRET,
})

// challenge() / verify() 转发到验证码服务；verify 成功后 issueTicket()
const { data } = await client.challenge('SLIDER')
await client.verify(data.id, trackData)
const ticket = await client.issueTicket({ ip, userAgent })
```

详见 [Node SDK README](frontend/packages/captcha-client/README.md)。

### 3. Java 后端

```xml
<dependency>
  <groupId>cn.cikian</groupId>
  <artifactId>captcha-client-spring-boot-starter</artifactId>
  <version>1.0.0</version>
</dependency>
```

```yaml
ck:
  captcha:
    service-url: https://cap.example.com
    app-id: ${CAPTCHA_APP_ID}
    app-secret: ${CAPTCHA_APP_SECRET}
```

配置项、接口与 ticket 用法见 [Java SDK README](backend/libraries/captcha-client-spring-boot-starter/README.md)。

## 本地跑一套完整服务

前置：**JDK 17**、Maven 3.9+、MySQL 5.7+、Redis 3.0+、Node 18+。

```bash
# 1. 建库并导入表结构与示例数据（已有库升级执行 db/migration-portal.sql）
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS cik_captcha DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
mysql -u root -p cik_captcha < backend/services/captcha-server/src/main/resources/db/schema.sql
mysql -u root -p cik_captcha < backend/services/captcha-server/src/main/resources/db/data.sql

# 2. 配置（数据库、Admin Token、Redis、SMTP、线上验证码应用）
cp backend/services/captcha-server/.env.example backend/services/captcha-server/.env
# 编辑 .env；该文件已被 .gitignore 忽略，启动时自动加载
# 门户相关必需：MAIL_*、CAPTCHA_ONLINE_APP_ID/SECRET、PORTAL_EMAIL_CODE_SECRET

# 3. 构建
cd backend
mvn -DskipTests -Dgpg.skip=true -Dmaven.javadoc.skip=true -Dmaven.source.skip=true clean install

# 4. 启动服务（业务 8088，管理 8089）
cd services/captcha-server
mvn spring-boot:run
```

```bash
# 以下命令另开终端、在仓库根目录执行
curl http://127.0.0.1:8088/actuator/health

# 管理端（5174）
cd frontend/apps/captcha-admin-ui && npm install && npm run dev

# 客户门户（5175，代理 /portal 与 /api/captcha 到 8088）
cd frontend/apps/captcha-portal-ui && npm install && npm run dev
```

管理端使用 `.env` 中的 `CAPTCHA_ADMIN_USERNAME` / `CAPTCHA_ADMIN_PASSWORD` 登录（默认本地为 `admin` / 见 `.env`）；完整步骤见 [服务端 README](backend/services/captcha-server/README.md) 与 [无 Docker 部署手册](docs/部署与安全/无Docker部署手册.md)。

## 下载产物（无需自己构建）

每次构建的产物都可以直接下载，不需要本地装 JDK / Node：

- **正式发布**：[Releases](https://github.com/Cikian/cik-verify/releases) — 服务端可执行 jar、Maven 库 jar、
  npm 包 tarball、管理端 / 客户门户静态包、建表 SQL 与部署示例，附 `SHA256SUMS.txt` 校验文件。
- **每次提交**：仓库 **Actions** 页面 → 对应运行 → 底部 **Artifacts**（推送到 `main`、提 PR 都会构建）。

| 产物 | 用途 |
|---|---|
| `captcha-server-1.0.0.jar` | 服务端可执行 jar（JDK 17，`java -jar` 直接起） |
| `captcha-1.0.0.jar` / `captcha-springboot-starter-1.0.0.jar` | 纯 Java 图片验证码库 / Spring Boot starter |
| `captcha-client-spring-boot-starter-1.0.0.jar` | 下游 Java SDK（HMAC + 一次性 ticket） |
| `cikian-captcha-web-1.0.0.tgz` / `cikian-captcha-client-1.0.0.tgz` | 浏览器封装 / Node SDK，`npm i ./xxx.tgz` 安装 |
| `captcha-admin-ui-dist.zip` / `captcha-portal-ui-dist.zip` | 管理端 / 客户门户静态站点（解压即部署） |
| `cik-verify-deploy-bundle.zip` | `schema.sql`、migration SQL、systemd / Nginx / env 示例、README |

构建流水线：[.github/workflows/build-release.yml](.github/workflows/build-release.yml)

```bash
# 推送到 main / 提 PR：只构建并上传 Actions Artifacts
# 推送 v* 标签：额外创建 Release 并挂载全部产物
git tag v1.0.0
git push origin v1.0.0
```

> CI 不启动 MySQL / Redis，因此构建阶段跳过集成测试；本机有中间件时用 `mvn test`（在 `backend/` 下）跑完整测试。

## 目录结构

```text
backend/
├── libraries/     # 发布到 Maven：captcha、captcha-springboot-starter、captcha-client-spring-boot-starter
├── services/      # 独立部署：captcha-server（业务 + 管理面 + 客户门户 API）
└── demos/         # 仅构建不发布：captcha-demo（8090）、captcha-showcase（8091）
frontend/
├── packages/      # 发布到 npm：@cikian/captcha-client、@cikian/captcha-web
├── apps/          # 独立部署：captcha-admin-ui（管理端）、captcha-portal-ui（客户门户）
└── internal/      # 内部工程不发布：captcha-web-sdk（tac 静态资源源码）
deploy/            # systemd / Nginx / env 示例
docs/              # 中文分类文档，入口 docs/文档索引.md
data/              # 本地运行期资源（gitignore）
```

## 开发命令

```bash
# 后端（在 backend/ 下执行）
cd backend
mvn -DskipTests=false -Dgpg.skip=true -Dmaven.javadoc.skip=true clean install
mvn -pl :captcha-server test

# 前端 npm 包
cd frontend/packages && pnpm install && pnpm -r typecheck && pnpm -r test && pnpm -r build

# 管理端 / 客户门户
cd frontend/apps/captcha-admin-ui && npm install && npm run build
cd frontend/apps/captcha-portal-ui && npm install && npm run build
```

## 关键约束

- 浏览器**不直连**验证码服务；服务端不配置 CORS，由下游后端代理。
- 每个下游项目使用独立 `appId` / `appSecret`；`appSecret` 只放在服务端，通过环境变量注入。
- ticket 为**一次性**凭证，有 TTL，由下游自己存储（Redis 或内存），消费后立即失效。
- 客户门户使用 HttpOnly Cookie 会话；邮箱验证码发送前必须通过线上人机验证；appSecret 只在创建/轮换时展示一次。
- 管理面独立端口（默认 8089）、Token + IP 白名单，默认关闭。
- 管理端支持背景图**批量上传**（单批最多 20 张、50MB），单张失败不影响其它文件。
- 套餐（应用数/类型/配额/TTL）由管理端配置；体验版默认 1 应用、仅 SLIDER/ROTATE、30/60/5000。
- Redis 故障按 **fail-closed** 处理；Java 侧 Redis 由内置 `crydis` 提供，配置前缀 `ck.crydis.*`。

## 文档

完整索引：[docs/文档索引.md](docs/文档索引.md)

- 接入：[客户门户使用手册](docs/接入与使用/客户门户使用手册.md) · [用户接入手册](docs/接入与使用/用户接入手册.md) · [SDK 契约文档](docs/接口文档/SDK契约文档-v1.md)
- 接口：[服务接口文档](docs/接口文档/服务接口文档-v1.md) · [管理接口文档](docs/接口文档/管理接口文档-v1.md) · [用户端接口文档](docs/接口文档/用户端接口文档-v1.md) · [签名测试向量](docs/接口文档/签名测试向量.md)
- 模块：[模块地图与打包部署](docs/部署与安全/模块地图与打包部署.md)（各模块位置、作用、打包发布命令）
- 部署：[无 Docker 部署手册](docs/部署与安全/无Docker部署手册.md) · [发布与部署手册](docs/部署与安全/发布与部署手册.md) · [安全设计与运维清单](docs/部署与安全/安全设计与运维清单.md)
