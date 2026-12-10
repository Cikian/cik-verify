# frontend —— 前端工程

| 目录 | 用途 | 工程 | 是否发布 |
|---|---|---|---|
| [`packages/`](packages/) | npm 发布包（pnpm workspace） | [@cikian/captcha-client](packages/captcha-client/README.md)、[@cikian/captcha-web](packages/captcha-web/README.md) | 发布到 npm |
| [`apps/`](apps/) | 独立部署应用 | [captcha-admin-ui](apps/captcha-admin-ui/README.md)（Vue 3 管理端） | 不发布，静态部署 |
| [`internal/`](internal/) | 内部工程 | [captcha-web-sdk](internal/captcha-web-sdk/readme.md)（tac 资源源码） | 不发布 |

## 常用命令

```bash
# npm 包：安装、类型检查、测试、构建
cd frontend/packages
pnpm install
pnpm -r typecheck
pnpm -r test
pnpm -r build

# 管理端（http://127.0.0.1:5174，/admin 代理到 8089）
cd frontend/apps/captcha-admin-ui
npm install
npm run dev
npm run build

# 内部 tac 资源：生产构建并同步进 @cikian/captcha-web
cd frontend/internal/captcha-web-sdk && npm run buildprod
cd ../../packages/captcha-web && npm run sync:tac && npm run check:tac
```

> 对外只发布 `@cikian/captcha-*`；`captcha-web-sdk` 为 `private` 内部工程，不发布、不对外提供源码。
