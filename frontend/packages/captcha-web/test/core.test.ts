import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createCaptcha, isSupported } from '../src/index.js';
import { enUSMessages } from '../src/messages.js';
import type { CaptchaWebError } from '../src/types.js';
import {
  FakeTAC,
  closeOnInit,
  failOnInit,
  flush,
  resetDom,
  successOnInit,
} from './helpers.js';

const BASE_OPTIONS = {
  challengeUrl: '/api/captcha/challenge',
  verifyUrl: '/api/captcha/verify',
  loader: 'tac' as const,
  assetBaseUrl: '/static/tac',
};

async function expectRejection(promise: Promise<unknown>): Promise<CaptchaWebError> {
  const error = await promise.then(
    () => {
      throw new Error('expected promise to reject');
    },
    (reason: CaptchaWebError) => reason,
  );
  return error;
}

describe('createCaptcha（浏览器封装）', () => {
  beforeEach(() => {
    resetDom();
    (window as unknown as { TAC: unknown }).TAC = FakeTAC;
  });

  it('成功：code=200 + data.ticket → resolve(ticket)，并正确传递配置/主题', async () => {
    successOnInit('ticket-abc');
    const captcha = createCaptcha({
      ...BASE_OPTIONS,
      type: 'SLIDER',
      theme: { logoUrl: '/logo.png', moveTrackMaskBgColor: '#FF4D6D' },
    });
    const promise = captcha.open();
    // open 幂等：重复调用返回同一个 Promise
    expect(captcha.open()).toBe(promise);
    expect(captcha.isOpen).toBe(true);
    const ticket = await promise;
    expect(ticket).toBe('ticket-abc');
    expect(captcha.isOpen).toBe(false);

    const instance = FakeTAC.instances[0]!;
    expect(instance.config.requestCaptchaDataUrl).toBe('/api/captcha/challenge');
    expect(instance.config.validCaptchaUrl).toBe('/api/captcha/verify');
    const style = instance.style as { logoUrl?: string; moveTrackMaskBgColor?: string; i18n: Record<string, string> };
    expect(style.logoUrl).toBe('/logo.png');
    expect(style.moveTrackMaskBgColor).toBe('#FF4D6D');
    expect(style.i18n.slider_title).toBe('拖动滑块完成拼图');

    // type 通过 requestChain 注入
    const chain = instance.config.__chains?.[0];
    expect(chain).toBeDefined();
    const requestParam = { data: {} as Record<string, unknown> };
    chain!.preRequest!('requestCaptchaData', requestParam);
    expect(requestParam.data.type).toBe('SLIDER');

    // 遮罩在成功后清理
    expect(document.querySelector('[data-cikian-captcha="overlay"]')).toBeNull();
  });

  it('SSR 安全：isSupported 在 jsdom 中为 true，模块导入不访问 window', () => {
    expect(isSupported()).toBe(true);
  });

  it('i18n：locale/messages 映射到 tac，setLocale 影响下一次打开', async () => {
    successOnInit('ticket-en');
    const captcha = createCaptcha({
      ...BASE_OPTIONS,
      locale: 'en-US',
      messages: { ...enUSMessages, tipsExpired: 'EXPIRED-CUSTOM' },
    });
    await captcha.open();
    const first = FakeTAC.instances[0]!;
    const firstI18n = (first.style as { i18n: Record<string, string> }).i18n;
    expect(firstI18n.slider_title).toBe('Drag the slider to fit the puzzle');
    expect(firstI18n.tips_4001).toBe('EXPIRED-CUSTOM');
    expect(firstI18n.overlayLabel).toBeUndefined();

    captcha.setLocale('zh-CN', {});
    successOnInit('ticket-zh');
    await captcha.open();
    const second = FakeTAC.instances[1]!;
    expect((second.style as { i18n: Record<string, string> }).i18n.slider_title)
      .toBe('拖动滑块完成拼图');
  });

  it('locale 会设置弹窗容器的 lang 与 aria-label', async () => {
    // 让 tac 的 init 不结束，以便检查打开中的遮罩属性。
    class PendingTAC extends FakeTAC {
      override init(): this {
        return this;
      }
    }
    (window as unknown as { TAC: unknown }).TAC = PendingTAC;
    const captcha = createCaptcha({ ...BASE_OPTIONS, locale: 'en-US' });
    void captcha.open().catch(() => undefined);
    await flush();
    const overlay = document.querySelector<HTMLElement>('[data-cikian-captcha="overlay"]');
    expect(overlay?.getAttribute('lang')).toBe('en-US');
    // 未传 messages 时回退默认中文
    expect(overlay?.getAttribute('aria-label')).toBe('安全验证');
    captcha.destroy();
  });

  it('资源加载失败：明确 reject reason=resource-load，并触发 onError', async () => {
    delete (window as unknown as { TAC?: unknown }).TAC;
    const onError = vi.fn();
    const captcha = createCaptcha({
      ...BASE_OPTIONS,
      loader: 'tac',
      onError,
      styleLoader: async () => undefined,
      scriptLoader: async () => {
        throw new Error('404');
      },
    });
    const error = await expectRejection(captcha.open());
    expect(error.reason).toBe('resource-load');
    expect(error.message).toContain('tac.js');
    expect(onError).toHaveBeenCalledTimes(1);
    expect(document.querySelector('[data-cikian-captcha="overlay"]')).toBeNull();
  });

  it('loader=load：通过 window.loadTAC 初始化', async () => {
    delete (window as unknown as { TAC?: unknown }).TAC;
    successOnInit('ticket-load');
    const loadTAC = vi.fn((tacDir: string, config: unknown, style?: unknown) => {
      expect(tacDir).toBe('/static/tac');
      return new FakeTAC(config as Record<string, unknown>, style);
    });
    (window as unknown as { loadTAC: unknown }).loadTAC = loadTAC;
    const captcha = createCaptcha({
      ...BASE_OPTIONS,
      loader: 'load',
      scriptLoader: async () => undefined,
    });
    await expect(captcha.open()).resolves.toBe('ticket-load');
    expect(loadTAC).toHaveBeenCalledTimes(1);
  });

  it('loader=auto：load.min.js 失败时回退到 js/tac.js', async () => {
    delete (window as unknown as { TAC?: unknown }).TAC;
    successOnInit('ticket-fallback');
    const loaded: string[] = [];
    const captcha = createCaptcha({
      ...BASE_OPTIONS,
      loader: 'auto',
      styleLoader: async () => undefined,
      scriptLoader: async (url) => {
        loaded.push(url);
        if (url.endsWith('load.min.js')) {
          throw new Error('404');
        }
        if (url.endsWith('js/tac.js')) {
          (window as unknown as { TAC: unknown }).TAC = FakeTAC;
          return;
        }
        throw new Error(`unexpected ${url}`);
      },
    });
    await expect(captcha.open()).resolves.toBe('ticket-fallback');
    expect(loaded.some((url) => url.endsWith('load.min.js'))).toBe(true);
    expect(loaded.some((url) => url.endsWith('js/tac.js'))).toBe(true);
  });

  it('重复 open 复用已注入脚本（loader 只调用一次）', async () => {
    delete (window as unknown as { TAC?: unknown }).TAC;
    successOnInit();
    const scriptLoader = vi.fn(async (url: string) => {
      if (url.endsWith('js/tac.js')) {
        (window as unknown as { TAC: unknown }).TAC = FakeTAC;
      }
    });
    const captcha = createCaptcha({
      ...BASE_OPTIONS,
      styleLoader: async () => undefined,
      scriptLoader,
    });
    await captcha.open();
    await captcha.open();
    expect(scriptLoader.mock.calls.filter(([url]) => String(url).endsWith('js/tac.js'))).toHaveLength(1);
  });

  it('verify 失败自动 reload（不 reject）', async () => {
    failOnInit();
    const captcha = createCaptcha(BASE_OPTIONS);
    const promise = captcha.open();
    await flush();
    const instance = FakeTAC.instances[0]!;
    expect(instance.reloadCount).toBe(1);
    // 未结束，仍处于打开状态
    expect(captcha.isOpen).toBe(true);
    captcha.destroy();
    await expectRejection(promise);
  });

  it('verify 返回 200 但缺少 ticket → reject ticket-missing（不静默放行）', async () => {
    FakeTAC.behavior = (tac) => {
      queueMicrotask(() => {
        (tac.config.validSuccess as (...args: unknown[]) => void)(
          { code: 200, msg: 'OK', data: null },
          undefined,
          tac,
        );
      });
    };
    const onError = vi.fn();
    const captcha = createCaptcha({ ...BASE_OPTIONS, onError });
    const error = await expectRejection(captcha.open());
    expect(error.reason).toBe('ticket-missing');
    expect(onError).toHaveBeenCalledTimes(1);
  });

  it('challenge 接口失败 → reject challenge-failed（fail-closed）', async () => {
    FakeTAC.configPatches.push((config) => {
      config.requestCaptchaData = async () => ({ code: 4000, msg: 'challenge 已失效', data: null });
    });
    FakeTAC.behavior = (tac) => {
      queueMicrotask(() => {
        void (tac.config.requestCaptchaData as () => Promise<unknown>)().catch(() => undefined);
      });
    };
    const captcha = createCaptcha(BASE_OPTIONS);
    const error = await expectRejection(captcha.open());
    expect(error.reason).toBe('challenge-failed');
    expect(error.code).toBe(4000);
  });

  it('用户关闭按钮：默认 reject {reason:"closed"}', async () => {
    closeOnInit();
    const captcha = createCaptcha(BASE_OPTIONS);
    const error = await expectRejection(captcha.open());
    expect(error.reason).toBe('closed');
    expect(error.trigger).toBe('button');
    expect(captcha.isOpen).toBe(false);
  });

  it('resolveOnClose=true 时 resolve 空字符串', async () => {
    closeOnInit();
    const captcha = createCaptcha({ ...BASE_OPTIONS, resolveOnClose: true });
    await expect(captcha.open()).resolves.toBe('');
  });

  it('ESC 关闭并回收焦点', async () => {
    const button = document.createElement('button');
    button.textContent = 'open';
    document.body.appendChild(button);
    button.focus();
    expect(document.activeElement).toBe(button);

    FakeTAC.behavior = () => undefined;
    const captcha = createCaptcha(BASE_OPTIONS);
    const promise = captcha.open();
    await flush();
    expect(document.activeElement?.getAttribute('tabindex')).toBe('-1');

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    const error = await expectRejection(promise);
    expect(error.reason).toBe('closed');
    expect(error.trigger).toBe('escape');
    expect(document.activeElement).toBe(button);
  });

  it('点击遮罩关闭', async () => {
    FakeTAC.behavior = () => undefined;
    const captcha = createCaptcha(BASE_OPTIONS);
    const promise = captcha.open();
    await flush();
    const overlay = document.querySelector<HTMLDivElement>('[data-cikian-captcha="overlay"]')!;
    overlay.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    const error = await expectRejection(promise);
    expect(error.reason).toBe('closed');
    expect(error.trigger).toBe('mask');
  });

  it('timeout 超时自动关闭', async () => {
    FakeTAC.behavior = () => undefined;
    const captcha = createCaptcha({ ...BASE_OPTIONS, timeout: 20 });
    const error = await expectRejection(captcha.open());
    expect(error.reason).toBe('timeout');
  });

  it('destroy() 中止进行中的 open，并清理遮罩/监听', async () => {
    FakeTAC.behavior = () => undefined;
    const captcha = createCaptcha(BASE_OPTIONS);
    const promise = captcha.open();
    await flush();
    expect(document.querySelector('[data-cikian-captcha="overlay"]')).not.toBeNull();
    captcha.destroy();
    const error = await expectRejection(promise);
    expect(error.reason).toBe('destroyed');
    expect(document.querySelector('[data-cikian-captcha="overlay"]')).toBeNull();
    // 监听已清理：再次派发 ESC 不应抛错
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
  });

  it('container 选项：遮罩挂载到指定容器', async () => {
    const container = document.createElement('div');
    container.id = 'captcha-root';
    document.body.appendChild(container);
    FakeTAC.behavior = () => undefined;
    const captcha = createCaptcha({ ...BASE_OPTIONS, container: '#captcha-root' });
    const promise = captcha.open();
    await flush();
    expect(container.querySelector('[data-cikian-captcha="overlay"]')).not.toBeNull();
    captcha.destroy();
    await expectRejection(promise);
  });

  it('默认 URL 与参数校验', () => {
    const captcha = createCaptcha();
    expect(captcha.isOpen).toBe(false);
    expect(() => createCaptcha(null as never)).toThrow(TypeError);
    expect(() => createCaptcha({ timeout: -1 })).toThrow(TypeError);
    expect(() => createCaptcha({ loader: 'bad' as never })).toThrow(TypeError);
    captcha.destroy();
  });
});
