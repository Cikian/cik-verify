import { createCaptcha } from './core.js';
import type { CaptchaInstance, CreateCaptchaOptions } from './types.js';

/** Vue 2 构造函数的最小结构化类型（不硬依赖 vue 2 的类型包）。 */
export interface Vue2ConstructorLike {
  prototype: Record<string, unknown> & { $captcha?: CaptchaInstance };
  use?: (plugin: unknown, ...options: unknown[]) => unknown;
}

/**
 * Vue 2 插件。
 *
 * ```ts
 * import Vue from 'vue'
 * import CaptchaPlugin from '@cikian/captcha-web/vue2'
 *
 * Vue.use(CaptchaPlugin, { challengeUrl: '/api/captcha/challenge' })
 * // 组件内：this.$captcha.open()
 * ```
 *
 * 注意：vue 不会被打进本包（peerDependency）。
 */
export const CaptchaPlugin = {
  install(Vue: Vue2ConstructorLike, options: CreateCaptchaOptions = {}): void {
    if (!Vue || !Vue.prototype) {
      throw new TypeError('[captcha-web] Vue 2 插件需要传入 Vue 构造函数');
    }
    Vue.prototype.$captcha = createCaptcha(options);
  },
};

/**
 * Vue 2 无组合式 API；提供函数式便捷入口（每次调用创建独立实例）。
 * 推荐在组件内使用 `this.$captcha` 以复用全局实例。
 */
export function useCaptcha(options: CreateCaptchaOptions = {}): CaptchaInstance {
  return createCaptcha(options);
}

export default CaptchaPlugin;
export type { CaptchaInstance, CreateCaptchaOptions };
