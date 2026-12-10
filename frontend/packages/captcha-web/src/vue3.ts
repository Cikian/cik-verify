import {
  getCurrentInstance,
  getCurrentScope,
  inject,
  onScopeDispose,
  type App,
  type InjectionKey,
  type Plugin,
} from 'vue';
import { createCaptcha } from './core.js';
import type { CaptchaInstance, CreateCaptchaOptions } from './types.js';

export const CAPTCHA_KEY: InjectionKey<CaptchaInstance> = Symbol('cikian-captcha');

declare module 'vue' {
  interface ComponentCustomProperties {
    /** CaptchaPlugin 注入的全局验证码实例。 */
    $captcha: CaptchaInstance;
  }
}

/**
 * Vue 3 组合式函数。
 *
 * - 在 `CaptchaPlugin` 安装后、且不传 `options` 时，复用插件提供的全局实例；
 * - 传入 `options` 则创建独立实例，并在组件 scope 销毁时自动 `destroy()`。
 *
 * ```ts
 * const captcha = useCaptcha()
 * const ticket = await captcha.open()
 * ```
 */
export function useCaptcha(options?: CreateCaptchaOptions): CaptchaInstance {
  const injected = getCurrentInstance() ? inject(CAPTCHA_KEY, null) : null;
  if (injected && options === undefined) {
    return injected;
  }
  const instance = createCaptcha(options ?? {});
  if (getCurrentScope()) {
    onScopeDispose(() => instance.destroy());
  }
  return instance;
}

/**
 * Vue 3 插件：安装后可通过 `useCaptcha()` 或 `this.$captcha` 使用。
 *
 * ```ts
 * app.use(CaptchaPlugin, { challengeUrl: '/api/captcha/challenge' })
 * ```
 */
export const CaptchaPlugin: Plugin<[CreateCaptchaOptions?]> = {
  install(app: App, options: CreateCaptchaOptions = {}) {
    const instance = createCaptcha(options);
    app.provide(CAPTCHA_KEY, instance);
    app.config.globalProperties.$captcha = instance;
    // Vue 3.5+ 支持 onUnmount；旧版本仅保留实例，不强制销毁。
    const withUnmount = app as App & { onUnmount?: (hook: () => void) => void };
    if (typeof withUnmount.onUnmount === 'function') {
      withUnmount.onUnmount(() => instance.destroy());
    }
  },
};

export default CaptchaPlugin;
export type { CaptchaInstance, CreateCaptchaOptions };
