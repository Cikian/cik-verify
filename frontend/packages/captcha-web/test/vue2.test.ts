import { describe, expect, it } from 'vitest';
import type { CaptchaInstance } from '../src/types.js';
import { CaptchaPlugin, useCaptcha } from '../src/vue2.js';

interface FakeVueConstructor {
  prototype: Record<string, unknown> & { $captcha?: CaptchaInstance };
  use?: (plugin: unknown, ...options: unknown[]) => unknown;
}

function createFakeVue(): FakeVueConstructor {
  const Vue = function FakeVue(): void {
    // 仅用于测试插件安装
  } as unknown as FakeVueConstructor;
  Vue.prototype = {};
  Vue.use = (plugin: unknown, ...options: unknown[]) => {
    const typed = plugin as { install?: (Vue: unknown, ...options: unknown[]) => void };
    typed.install?.(Vue, ...options);
    return Vue;
  };
  return Vue;
}

describe('Vue 2 适配', () => {
  it('Vue.use(CaptchaPlugin, options) 注入 this.$captcha', () => {
    const Vue = createFakeVue();
    Vue.use?.(CaptchaPlugin, { challengeUrl: '/c', verifyUrl: '/v' });
    expect(Vue.prototype.$captcha).toBeDefined();
    expect(typeof Vue.prototype.$captcha!.open).toBe('function');
    Vue.prototype.$captcha!.destroy();
  });

  it('直接 install 也支持', () => {
    const Vue = createFakeVue();
    CaptchaPlugin.install(Vue, {});
    expect(typeof Vue.prototype.$captcha!.open).toBe('function');
  });

  it('非法 Vue 构造函数抛 TypeError', () => {
    expect(() => CaptchaPlugin.install({} as never)).toThrow(TypeError);
  });

  it('useCaptcha 便捷入口返回独立实例', () => {
    const instance = useCaptcha({ challengeUrl: '/c' });
    expect(typeof instance.open).toBe('function');
    expect(instance.isOpen).toBe(false);
    instance.destroy();
  });
});
