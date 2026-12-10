# CikVerify 管理控制台（captcha-admin-ui）

Vue 3 + Vite 管理端：对接管理接口 `/admin/v1`，管理应用、Secret、配额、背景图资源、客户用户、套餐与审计日志。独立静态部署，不使用 Docker。

## 前置条件

- Node.js ≥ 18（开发验证环境 Node 22 / npm 10）、npm ≥ 10 或 pnpm ≥ 9
- 已启动 `captcha-server`，并开启管理端口 `8089`（或改用离线 mock）

## 快速开始

### 1. 在服务端开启管理端口

编辑 `backend/services/captcha-server/.env` 并重启服务端：

```env
CAPTCHA_ADMIN_ENABLED=true
CAPTCHA_ADMIN_PORT=8089
CAPTCHA_ADMIN_BIND=127.0.0.1
# 管理端网页登录：用户名 + 密码（生产必须修改）
CAPTCHA_ADMIN_USERNAME=admin
CAPTCHA_ADMIN_PASSWORD=请替换为强密码
CAPTCHA_ADMIN_SESSION_TTL_HOURS=12
CAPTCHA_ADMIN_ALLOWED_IPS=127.0.0.1/32
```

### 2. 安装并启动管理端

```bash
cd frontend/apps/captcha-admin-ui
npm install
npm run dev
```

打开 <http://127.0.0.1:5174>，使用上面的 `CAPTCHA_ADMIN_USERNAME` / `CAPTCHA_ADMIN_PASSWORD` 登录。登录成功后服务端签发会话 token，前端只存 `sessionStorage`，关闭标签页即失效。

开发期 Vite 把 `/admin` 代理到 `http://127.0.0.1:8089`，浏览器同源请求，无需服务端配置 CORS。

### 3. 没有后端时看页面（Mock）

新建 `.env.development.local`（优先级高于 `.env.development`）：

```env
VITE_USE_MOCK=true
```

重启 dev server 后，任意用户名 + 6 位以上密码即可登录（密码输入 `invalid` 模拟 4011）；数据来自内存 mock。生产必须为 `false`。

Mock 覆盖全部页面数据：应用（名称 / 归属用户 / 来源 / 套餐）、用户（搜索 / 分页 / 详情 / 启停 / 切换套餐）、套餐（CRUD / 启停 / 同步应用数）、审计（动作 / 关键词 / 日期筛选与分页）、资源批量上传（模拟上传进度与逐张成功/失败，OSS 未配置时逐张返回失败原因）。mock 中的写操作会追加审计记录，便于演示审计页与列表联动。

## 配置

复制 `.env.example` 为 `.env.local` 按需覆盖：

| 变量 | 默认值 | 说明 |
|---|---|---|
| `VITE_ADMIN_API_BASE` | `/admin/v1` | 管理 API 基址，生产保持同源相对路径 |
| `VITE_USE_MOCK` | `false` | `true` 时使用离线 mock，生产必须 `false` |
| `VITE_ADMIN_PROXY_TARGET` | `http://127.0.0.1:8089` | 仅 Vite dev server 使用，`/admin` 代理目标（管理端口，不是 8088） |

## 端口与访问地址

| 用途 | 地址 |
|---|---|
| 开发 | `http://127.0.0.1:5174` |
| 构建产物预览 | `http://127.0.0.1:4174` |
| 管理 API（开发期经代理） | `/admin/v1` → `http://127.0.0.1:8089` |

## 页面

| 页面 | 功能 |
|---|---|
| 登录 | 用户名 + 密码登录（服务端 `.env` 配置）；401/4011 自动回登录页；连续失败会被临时锁定 |
| 总览 | 服务状态、应用数量、Redis 状态；顶部每 60 秒刷新 |
| 应用 | 新增/编辑/删除、启停、Secret 轮换（明文只展示一次）、类型/配额/TTL/IP 白名单；列表展示名称 / 归属用户 / 来源 / 套餐，并支持关键词、来源、套餐筛选 |
| 资源 | 单张上传 JPG/PNG（≤5MB）与批量上传（一次最多 20 张、整批 ≤50MB）、队列逐张状态与失败重试、本地或 OSS 存储、启停、预览、删除、OSS 缩略图后缀 |
| 用户 | 客户用户搜索（邮箱 / 昵称）、套餐 / 状态筛选、分页；详情弹窗含应用列表、启停账号、切换套餐（提示同步应用数） |
| 套餐 | 套餐卡片列表、创建 / 编辑 / 启停 / 删除；配置应用上限、类型多选、三项配额、Ticket TTL、排序与启用状态，保存提示同步应用数 |
| 审计 | 按动作 / 关键词 / 日期范围（最大 90 天）筛选操作审计，分页展示动作中文标签、目标、IP 与详情 |
| 用量 | 按 `appId` 查询近 7 天（最长 31 天）挑战/校验量 |

接口契约见 [管理接口文档 v1](../../../docs/接口文档/管理接口文档-v1.md)（含 §5 客户门户扩展：应用新增字段、用户、套餐、审计、批量上传）。

批量上传使用 `POST /admin/v1/resources/batch`（multipart，`files` 可重复，另带 `captchaType` / `storageType` / `tag`）：

- 前端限制：单批最多 20 张、单张 ≤5MB、整批 ≤50MB，超限文件在加入队列时直接提示原因；
- 一次请求提交全部待上传文件，服务端逐文件返回结果（严格按提交顺序），前端按顺序 + 文件名兜底回填每张状态；
- 上传进度使用 XMLHttpRequest 的上传阶段字节进度，失败文件可用「重试失败项」作为新批次重新提交；
- 单张上传入口保留，走原有 `POST /admin/v1/resources`。

## 构建与部署

```bash
cd frontend/apps/captcha-admin-ui
npm run typecheck   # vue-tsc --noEmit
npm run build       # 产物 dist/
npm run preview     # 本地预览构建产物
```

生产要点：

- 把 `dist/` 放到 Nginx 静态目录，`/admin/` 同源反代到管理端口 `8089`，不要指向业务端口 `8088`。
- 管理站点只在内网或独立域名暴露，建议叠加 HTTPS 与 IP 白名单。
- 服务端管理配置（用户名密码、会话时长、绑定地址、允许 IP）见 [captcha-server README](../../../backend/services/captcha-server/README.md)；完整部署见 [无 Docker 部署手册](../../../docs/部署与安全/无Docker部署手册.md)。

## 相关文档

- [管理接口文档 v1](../../../docs/接口文档/管理接口文档-v1.md)
- [captcha-server README](../../../backend/services/captcha-server/README.md)
- [无 Docker 部署手册](../../../docs/部署与安全/无Docker部署手册.md)
- 总索引：[docs/文档索引.md](../../../docs/文档索引.md)
