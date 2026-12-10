import { describe, expect, it } from 'vitest';
import { createApp, defineComponent, h } from 'vue';
import { CAPTCHA_KEY, CaptchaPlugin, useCaptcha } from '../src/vue3.js';

describe('Vue 3 适配', () => {
  it('CaptchaPlugin 注入全局实例（useCaptcha / this.$captcha 同一实例）', () => {
    let injected: unknown;
    const Comp = defineComponent({
      setup() {
        injected = useCaptcha();
        return () => h('div');
      },
    });
    const app = createApp(Comp);
    app.use(CaptchaPlugin, { challengeUrl: '/c', verifyUrl: '/v' });
    const globalInstance = app.config.globalProperties.$captcha;
    expect(globalInstance).toBeDefined();
    expect(typeof globalInstance.open).toBe('function');
    expect(globalInstance.isOpen).toBe(false);

    const root = document.createElement('div');
    document.body.appendChild(root);
    app.mount(root);
    expect(injected).toBe(globalInstance);
    app.unmount();
    root.remove();
  });

  it('CAPTCHA_KEY 可用于 provide/inject', () => {
    expect(CAPTCHA_KEY.toString()).toContain('cikian-captcha');
  });

  it('无插件时可创建独立实例（不会自动打开）', () => {
    const captcha = useCaptcha({ challengeUrl: '/c', verifyUrl: '/v' });
    expect(captcha.isOpen).toBe(false);
    captcha.destroy();
    // 再次调用返回新实例
    const second = useCaptcha();
    expect(second).not.toBe(captcha);
    second.destroy();
  });
});
