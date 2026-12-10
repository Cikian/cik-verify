# CikVerify 客户门户（captcha-portal-ui）

CikVerify 行为验证码 SaaS 的客户自助门户：营销首页（含线上验证码体验）、邮箱注册 / 登录 / 找回密码、
控制台（应用自助、密钥轮换、用量统计、接入文档、账户安全、套餐）以及用户协议 / 隐私政策。
独立静态部署，不使用 Docker。

- 技术栈：Vue 3 + Vite 6 + TypeScript + vue-router 4 + lucide-vue-next
- 人机验证：npm 线上版 `@cikian/captcha-web@1.0.0`（默认从官方 CDN `https://cdn.cap.cikian.cn/assets/tac`
  加载 tac 资源），**不引入 `frontend/packages` 的本地 workspace 包**，浏览器只调用同源
  `/api/captcha/challenge` 与 `/api/captcha/verify`
- 门户接口：同源 `/portal/v1/**`，HttpOnly Cookie 会话（`ck_portal_session`）
- 字体：`@fontsource/fira-sans` / `@fontsource/fira-code` 本地打包，不请求 Google Fonts

## 前置条件

- Node.js ≥ 18（开发验证：Node 22.21 / npm 10.9）
- 可选：已启动 `captcha-server`（业务端口 8088）用于真实接口联调；只查看页面可开启 mock（见下）

## 快速开始

```bash
cd frontend/apps/captcha-portal-ui
npm install
npm run dev          # http://127.0.0.1:5175
```

开发期 Vite 将 `/portal` 与 `/api/captcha` 同源代理到 `VITE_PORTAL_PROXY_TARGET`（默认
`http://127.0.0.1:8088`），浏览器不会产生跨域请求。

### 没有后端时查看页面（Mock）

新建 `.env.development.local`（已被 `.gitignore` 忽略）：

```env
VITE_USE_MOCK=true
```

重启 dev server 后：

- 演示账号：`demo@cikverify.dev` / `Demo12345`（预置 1 个体验版应用）
- 邮箱验证码固定 `123456`
- 人机验证直接放行（不访问 `/api/captcha/**`）
- 登录密码输入 `4104` 可模拟「需要人机验证」，自动完成验证后会以 4101（邮箱或密码错误）结束
- 同一账号连续输错 3 次要求人机验证、5 次锁定
- 体验版 `maxApps=1`，创建第二个应用返回 4106

生产环境必须保持 `VITE_USE_MOCK=false`。

## 环境变量

复制 `.env.example` 为 `.env.local` 按需覆盖（`.env.development` 提供开发默认值）：

| 变量 | 默认值 | 说明 |
|---|---|---|
| `VITE_PORTAL_API_BASE` | `/portal/v1` | 门户 API 基址，生产保持同源相对路径 |
| `VITE_USE_MOCK` | `false` | `true` 时使用内置离线 mock，生产必须 `false` |
| `VITE_PORTAL_PROXY_TARGET` | `http://127.0.0.1:8088` | 仅 Vite dev / preview 使用，`/portal` 与 `/api/captcha` 的代理目标 |

## 端口与代理

| 用途 | 地址 |
|---|---|
| 开发 | `http://127.0.0.1:5175` |
| 构建产物预览 | `http://127.0.0.1:4175` |
| 门户 API（开发期经代理） | `/portal/v1` → `http://127.0.0.1:8088` |
| 验证码代理（开发期经代理） | `/api/captcha/**` → `http://127.0.0.1:8088` |

## 页面清单

| 路由 | 页面 | 功能 |
|---|---|---|
| `/` | 营销首页 | 导航、Hero、5 种验证码能力、注册前可体验的线上验证码、接入三步、体验版/专业版定价（专业版「即将上线」）、FAQ、页脚 |
| `/register` | 注册 | 邮箱 + 人机验证（发送验证码前必须通过）+ 邮箱验证码 + 密码强度 + 协议勾选；4108 / 4291 / 4105 / 倒计时完整 |
| `/login` | 登录 | 邮箱密码登录；收到 4104 自动弹出线上验证码并重试一次；4101/4102/4103 提示 |
| `/forgot-password` | 找回密码 | 邮箱 → 人机验证 → 验证码 → 新密码；防邮箱枚举提示；成功后会话全部失效 |
| `/console` | 控制台概览 | 欢迎卡、套餐/配额、应用数、今日用量、最近应用、最近操作、快速开始 |
| `/console/apps` | 应用管理 | 列表 + 创建 + 详情抽屉（凭证一次性展示、改名、启停、轮换 secret、删除、近 14 天用量图、接入代码片段） |
| `/console/usage` | 用量统计 | 应用选择、近 7/14/30 天或自定义范围（≤31 天）、图表 + 每日明细 |
| `/console/docs` | 接入文档 | 快速开始、凭证、前端/后端接入、验证码类型、错误码、安全清单、FAQ |
| `/console/account` | 账户设置 | 账号资料、修改密码、退出所有设备、最近操作 |
| `/console/plan` | 套餐与升级 | 当前体验版配额、专业版/企业版「即将上线 / 联系升级」占位、套餐对比 |
| `/terms`、`/privacy` | 用户协议 / 隐私政策 | 中文占位文本，明确标注「正式上线前替换」 |
| 其他 | 404 兜底 | 返回首页 / 登录控制台 |

## 接口契约覆盖

唯一契约：`docs/接口文档/用户端接口文档-v1.md`。所有请求统一经 `src/api/client.ts`
（同源 Cookie、`credentials: same-origin`、`cache: no-store`、envelope 解析、401/4012 统一处理）。

| 契约接口 | 封装函数 | 使用位置 |
|---|---|---|
| `GET /portal/v1/meta` | `fetchMeta` | 首页能力/定价、页脚支持邮箱、页脚文档标记（失败回退契约兜底数据） |
| `POST /portal/v1/auth/email-code` | `sendEmailCode` | 注册（REGISTER）、找回密码（RESET_PASSWORD）；发送前先 `openCaptcha()` 拿 ticket，4105 自动重新验证一次 |
| `POST /portal/v1/auth/register` | `register`（经 session store `signUp`） | 注册页 |
| `POST /portal/v1/auth/login` | `login`（经 session store `signIn`） | 登录页；4104 自动打开线上验证码后重试 |
| `POST /portal/v1/auth/password/reset` | `resetPassword` | 找回密码页 |
| `GET /portal/v1/auth/me` | `fetchMe`（`silentUnauthorized`，经 session store `ensureSession`） | 路由守卫、营销页登录态探测、控制台布局刷新 |
| `POST /portal/v1/auth/logout` | `logout` | 控制台退出登录 |
| `POST /portal/v1/auth/logout-all` | `logoutAll` | 账户设置「退出所有设备」 |
| `POST /portal/v1/auth/password` | `changePassword` | 账户设置修改密码 |
| `GET /portal/v1/audit?limit=20` | `fetchAudit` | 概览最近操作、账户设置 |
| `GET /portal/v1/apps` | `fetchApps` | 概览、应用管理、用量统计 |
| `POST /portal/v1/apps` | `createApp` | 应用创建（secret 一次性弹窗） |
| `GET /portal/v1/apps/{appId}` | `fetchApp` | 已封装；应用详情当前复用列表数据，后续可切换为进入抽屉时刷新 |
| `PUT /portal/v1/apps/{appId}` | `renameApp` | 详情抽屉内改名 |
| `POST /portal/v1/apps/{appId}/enable` / `disable` | `enableApp` / `disableApp` | 列表快捷启停、详情抽屉启停 |
| `POST /portal/v1/apps/{appId}/rotate-secret` | `rotateSecret` | 详情抽屉轮换（确认 → 一次性 secret 弹窗） |
| `DELETE /portal/v1/apps/{appId}` | `deleteApp` | 详情抽屉删除（二次确认） |
| `GET /portal/v1/apps/{appId}/usage?from&to` | `fetchUsage` | 详情抽屉近 14 天、用量统计页 |
| `POST /api/captcha/challenge`、`/verify` | `openCaptcha()`（`@cikian/captcha-web`） | 首页体验、注册/找回密码发送前、登录 4104 风控 |

错误码映射见 `src/api/errors.ts`（403/4012/4032/4100–4109/4291/5000 与 4106 的 `data.maxApps`）。

## 设计与可访问性

- 设计令牌：`src/styles/tokens.css`；品牌色 `#5b6cff → #7c5cff` 渐变点缀，浅色现代 SaaS：
  大留白、细边框卡片、柔和阴影，营销页与登录后控制台共用同一套令牌。
- 字体：Fira Sans（正文/标题）+ Fira Code（代码、ID、数字）本地打包；中文回退系统字体。
- 图标：全部使用 `lucide-vue-next`，无 emoji 图标。
- 交互：所有可点击元素 `cursor: pointer`、可见 `:focus-visible` 焦点环、过渡 150–300ms；
  `prefers-reduced-motion: reduce` 下关闭动画。
- 响应式：375 / 768 / 1024 / 1440 断点，移动端侧边栏为抽屉并支持 Esc 关闭与焦点归还；
  营销导航在 ≤900px 折叠为菜单。
- 弹窗/抽屉：焦点陷阱、Esc 关闭、关闭后焦点归还、body 滚动锁（嵌套计数）；
  secret 一次性弹窗必须勾选「已保存」才能关闭。

## 构建与类型检查

```bash
npm run typecheck    # vue-tsc --noEmit
npm run build        # vue-tsc --noEmit && vite build → dist/
npm run preview      # 本地预览构建产物（4175）
```

已在本机执行通过：`npm run typecheck`（无错误）、`npm run build`（产物在 `dist/`）。
`dist/`、`node_modules/`、`.env.local`、`.env.*.local` 均在 `.gitignore` 中，不提交。

## 生产部署

- 把 `dist/` 放到 Nginx 静态目录，独立门户域名（例如 `https://portal.example.com`）。
- 同源反代：

```nginx
location /portal/ {
    proxy_pass http://127.0.0.1:8088;
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
}

location /api/captcha/ {
    proxy_pass http://127.0.0.1:8088;
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
}
```

- SPA 回退：`try_files $uri $uri/ /index.html;`。
- 服务端需按契约配置 `PORTAL_PUBLIC_BASE_URL`、`PORTAL_ORIGIN_CHECK=true`、`PORTAL_COOKIE_SECURE=true`
  （HTTPS）；本地开发可关闭 Origin 校验与 Secure Cookie（见下）。
- 部署细节见 `docs/部署与安全/无Docker部署手册.md`（三域名方案）。

## 与后端联调（需要后端配合）

1. **验证码代理**：`captcha-server` 需由 `captcha-client-spring-boot-starter` 注册
   `/api/captcha/challenge` 与 `/api/captcha/verify`，并注入线上应用身份
   （`CAPTCHA_ONLINE_APP_ID` / `CAPTCHA_ONLINE_APP_SECRET`）。否则首页体验与注册「发送验证码」不可用。
2. **本地 Origin / Cookie**：Vite 端口 5175 与后端 8088 不同源，本地联调需后端设置
   `PORTAL_ORIGIN_CHECK=false`、`PORTAL_COOKIE_SECURE=false`；生产必须为 `true`。
3. **邮件服务**：真实注册/找回密码需要配置 `MAIL_*`（465 SMTPS）；否则 `/auth/email-code` 会失败。
4. **同源部署**：生产 Nginx 必须把 `/portal` 与 `/api/captcha` 反代到 8088，不要开启 CORS。
5. **登录/注册响应中的 plan**：契约示例只含 `{ code, name }`，前端登录/注册后会立即请求
   `/auth/me` 补全套餐详情并在界面使用兜底值；若后端后续直接返回完整套餐，前端无需改动。

## 契约缺口 / 已知问题

以下为按契约实现时的取舍，未擅自修改 `docs/`：

1. 契约未提供「修改昵称」接口 → 账户设置中昵称只读展示，标注「昵称暂不支持修改」。
2. 契约未提供「套餐变更 / 升级下单」接口 → 套餐页升级入口为「即将上线」，专业版/企业版仅提供
   `mailto:` 联系升级占位。
3. 契约未提供应用详情中的「secret 状态 / 上次轮换时间 / 旧 secret 到期时间」字段 →
   详情抽屉只展示 appId 与一次性说明，轮换成功后在弹窗中展示 `previousSecretExpiresAt`。
4. 契约未约定 `GET /apps/{appId}` 与列表数据的时效差异 → 详情抽屉直接使用列表数据（避免额外请求），
   `fetchApp` 已封装备用。
5. `4104` 响应中的 `data.requiresCaptcha` 未使用：前端按错误码 4104 直接触发线上验证码并重试一次。
6. mock 模式仅用于本地自测，验证码、邮件与错误计数均为模拟，不代表真实服务端行为。
7. 首页/页脚「接入文档」链接指向登录后的 `/console/docs`，未登录会先跳转登录页。

## 目录结构

```text
captcha-portal-ui/
├── index.html
├── vite.config.ts            # 5175 / proxy /portal + /api/captcha
├── tsconfig.json
├── .env.development          # 开发默认（真实接口）
├── .env.example
├── public/favicon.svg
└── src/
    ├── main.ts               # 字体、样式、路由、全局 401 处理
    ├── App.vue
    ├── api/                  # client / errors / portal / mock / types
    ├── services/captcha.ts   # @cikian/captcha-web 封装 + mock 放行
    ├── stores/               # session / toast / meta
    ├── composables/          # useModal / useMediaQuery / useCountdown
    ├── utils/                # format / validation / clipboard / scrollLock
    ├── styles/               # tokens.css / base.css
    ├── layouts/              # MarketingLayout / AuthLayout / ConsoleLayout
    ├── components/           # ui / layout / marketing / apps
    └── views/                # 营销页、认证页、console/*、404
```

## 相关文档

- [用户端接口文档 v1](../../../docs/接口文档/用户端接口文档-v1.md)
- [用户接入手册](../../../docs/接入与使用/用户接入手册.md)
- [客户门户使用手册](../../../docs/接入与使用/客户门户使用手册.md)
- [文档索引](../../../docs/文档索引.md)
