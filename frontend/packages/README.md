# npm 包（pnpm workspace）

`frontend/packages` 是 pnpm workspace，包含两个发布到 npm 的包：

| 包 | 用途 | 运行环境 | 文档 |
|---|---|---|---|
| [`@cikian/captcha-client`](./captcha-client/README.md) | Node SDK：HMAC 签名、challenge/verify 转发、一次性 ticket 签发与消费，适配 h3/Express/原生 Node | Node ≥ 18 | [README](./captcha-client/README.md) |
| [`@cikian/captcha-web`](./captcha-web/README.md) | 浏览器封装：`createCaptcha()`，支持原生 JS / Vue 2 / Vue 3 / Nuxt，加载 tac 静态资源并支持 i18n | 浏览器 | [README](./captcha-web/README.md) |

## 安装

```bash
npm i @cikian/captcha-client   # 后端；用 Redis 存 ticket 时再加 ioredis
npm i @cikian/captcha-web      # 前端
```

## 典型分工

- 浏览器只调用宿主后端的同源接口；后端用 `@cikian/captcha-client` 签名并转发到验证码服务。
- verify 成功后后端签发一次性 ticket；前端拿到 ticket 随业务请求提交，后端 `consumeTicket` 后执行业务。

## 本地开发

```bash
pnpm install
pnpm -r build
pnpm -r test
```

## 相关文档

- [SDK 契约文档 v1](../../docs/接口文档/SDK契约文档-v1.md)
- [服务接口文档 v1](../../docs/接口文档/服务接口文档-v1.md)
- [用户接入手册](../../docs/接入与使用/用户接入手册.md)

## License

暂未指定（UNLICENSED）。
