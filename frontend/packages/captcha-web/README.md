# @cikian/captcha-web

CikVerify 官方浏览器封装：框架无关 `createCaptcha()`，支持原生 JS、Vue 2/3、Nuxt，验证通过后返回一次性 `ticket`。

- 安装：`npm i @cikian/captcha-web`
- 运行环境：浏览器（SSR 安全：导入不访问 `window`，`open()` 需在客户端调用）

## 安装

```bash
npm i @cikian/captcha-web
```

默认使用官方 CDN `https://cdn.cap.cikian.cn/assets/tac`，**无需复制 tac 文件**；
只有自托管或私有 CDN 时才需要配置 `assetBaseUrl`。

## 快速开始

```html
<button id="send">发送验证码</button>

<script type="module">
  import { createCaptcha } from '@cikian/captcha-web';

  const captcha = createCaptcha({
    challengeUrl: '/api/captcha/challenge', // 你的同源后端
    verifyUrl: '/api/captcha/verify',
  });

  document.querySelector('#send').addEventListener('click', async () => {
    try {
      const ticket = await captcha.open(); // 用户完成验证后 resolve
      await fetch('/api/auth/send-code', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ captchaTicket: ticket }),
      });
    } catch (error) {
      if (error.reason !== 'closed') console.warn('[captcha]', error.reason);
    }
  });
</script>
```

## 配置项

| 选项 | 默认值 | 说明 |
|---|---|---|
| `challengeUrl` | `/api/captcha/challenge` | 你的后端 challenge 接口（同源） |
| `verifyUrl` | `/api/captcha/verify` | 你的后端 verify 接口 |
| `type` | 服务端 defaultType | `SLIDER` / `ROTATE` / `CONCAT` / `WORD_IMAGE_CLICK` / `POW` |
| `locale` | `zh-CN` | 弹窗 `lang`/`aria-label`，不会自动切换文案 |
| `messages` | 中文默认 | 宿主翻译，缺失字段回退中文 |
| `assetBaseUrl` | 官方 CDN | 自托管/私有 CDN 时覆盖（`tacDir` 已废弃，等价） |
| `theme` | — | `logoUrl` / `bgUrl` / `btnUrl` / `moveTrackMaskBgColor` / `moveTrackMaskBorderColor` |
| `timeout` | `0` | 整体超时（毫秒），`0` 表示不限制用户操作时间 |
| `headers` | `{}` | challenge/verify 额外请求头（如 CSRF token） |
| `loader` | `tac` | `tac` 直接加载 `js/tac.min.js`（失败回退 `tac.js`）；`auto`/`load` 兼容旧 `load.min.js` |
| `resolveOnClose` | `false` | 用户关闭时 resolve 空字符串，默认 reject |
| `closeOnMaskClick` / `closeOnEscape` | `true` | 点击遮罩 / ESC 关闭 |
| `container` | `document.body` | 挂载父元素（选择器或 DOM 元素） |
| `onError` | — | 致命错误回调；普通校验失败会自动刷新，不触发 |

## 常见用法

### Vue 3

```ts
// main.ts
import { createApp } from 'vue';
import { CaptchaPlugin } from '@cikian/captcha-web/vue3';
import App from './App.vue';

createApp(App)
  .use(CaptchaPlugin, { challengeUrl: '/api/captcha/challenge', verifyUrl: '/api/captcha/verify' })
  .mount('#app');
```

```ts
// 组件内
import { useCaptcha } from '@cikian/captcha-web/vue3';
const captcha = useCaptcha(); // 复用插件实例；传 options 可创建独立实例
const ticket = await captcha.open();
```

### Vue 2

```ts
import Vue from 'vue';
import CaptchaPlugin from '@cikian/captcha-web/vue2';

Vue.use(CaptchaPlugin, { challengeUrl: '/api/captcha/challenge', verifyUrl: '/api/captcha/verify' });
// 组件内：const ticket = await this.$captcha.open();
```

### 国际化

弹窗文案默认中文，由 `messages` 决定；`locale` 只影响弹窗的 `lang` 与 `aria-label`。

```ts
import { createCaptcha, enUSMessages } from '@cikian/captcha-web';

const captcha = createCaptcha({
  challengeUrl: '/api/captcha/challenge',
  verifyUrl: '/api/captcha/verify',
  locale: 'en-US',
  messages: enUSMessages, // 或传宿主自有翻译，缺失字段回退中文
});
captcha.setLocale('zh-CN', {}); // 下一次 open() 生效，空对象恢复默认中文
```

## 注意事项

- 浏览器只访问**你的同源后端**，不要直接调用验证码服务；`appSecret` 只留在后端。
- 成功需后端 verify 返回 `{ code: 200, data: { ticket } }`；建议用 `@cikian/captcha-client` 适配器签发 ticket。
- 用户关闭默认 reject `{ reason: 'closed' }`；`resolveOnClose: true` 时 resolve `''`。
- 其他 `reason`：`resource-load`（CDN/CSP/网络）、`timeout`、`ticket-missing`、`unsupported`（SSR 调用）、`destroyed`（主动调用 `destroy()`）、`challenge-failed`、`init-failed`。
- 普通校验失败会自动重新拉取验证码，不会 reject 到调用方。
- ticket 一次性、默认 120 秒，并绑定客户端 IP/UA；消费失败需重新验证。
- `open()` 重复调用会复用同一个 Promise；组件卸载请调用 `captcha.destroy()`。
- Nuxt 中用 `<ClientOnly>` 包裹或只在点击回调里调用 `open()`，后端配套使用 `@cikian/captcha-client`。
- 自托管时把 `tac/` 放入静态目录，并让 CSP 放行 CDN 或自托管路径。

## 相关文档

- [SDK 契约文档 v1](../../../docs/接口文档/SDK契约文档-v1.md)：浏览器封装行为与错误语义
- [服务接口文档 v1](../../../docs/接口文档/服务接口文档-v1.md)：服务端 API 与错误码
- [用户接入手册](../../../docs/接入与使用/用户接入手册.md)：前端接入与 i18n 示例
- 后端配套使用 [`@cikian/captcha-client`](../captcha-client/README.md)
