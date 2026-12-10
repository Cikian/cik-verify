# CikVerify 前端 tac 资源工程（captcha-web-sdk）

内部 webpack 工程（`package.json` 已设置 `"private": true`，不发布）：只负责构建验证码弹窗的 `tac` 静态资源，生产构建后同步进 `@cikian/captcha-web`。使用方不要安装或直接引用本工程。

## 前置条件

- Node.js ≥ 18（与 `@cikian/captcha-web` 的 `engines` 一致）、npm（本目录独立安装依赖，不在 pnpm workspace 内）

## 构建与同步

```bash
cd frontend/internal/captcha-web-sdk
npm install
npm run buildprod
```

产物：

```text
frontend/internal/captcha-web-sdk/dist/tac/
├── js/tac.min.js
└── css/tac.css
```

```bash
cd ../../packages/captcha-web
npm run sync:tac
npm run check:tac
```

同步后发布包内为 `tac/js/tac.js`、`tac/css/tac.css`（`tac.min.js` 的副本，作为 CDN 不可用时的兜底），不包含 `src/`。

开发调试：`npm start`（webpack dev server，端口 3000）或 `npm run build`（development 构建）。

## 使用方式

业务方只安装 npm 包：

```bash
npm install @cikian/captcha-web
```

用法、`locale` / `messages` 国际化见 [@cikian/captcha-web README](../../packages/captcha-web/README.md)。

## 发布约束

- 不发布本工程；发布包里只同步压缩后的 tac 资源，禁止带 sourceMap 或调试 `console`。
- 默认 CDN：`https://cdn.cap.cikian.cn/assets/tac/`。
- 相关文档：[SDK 契约文档 v1](../../../docs/接口文档/SDK契约文档-v1.md) · [用户接入手册](../../../docs/接入与使用/用户接入手册.md)。
