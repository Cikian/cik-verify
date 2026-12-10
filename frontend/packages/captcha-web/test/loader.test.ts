import { beforeEach, describe, expect, it, vi } from 'vitest';
import {
  CaptchaResourceError,
  clearTacResourceCache,
  isSupported,
  loadTacFactory,
} from '../src/loader.js';
import { FakeTAC, resetDom } from './helpers.js';

const BASE = {
  assetBaseUrl: '/static/tac',
  loader: 'tac' as const,
  loadUrl: '/static/tac/load.min.js',
  tacJsUrl: '/static/tac/js/tac.js',
  tacCssUrl: '/static/tac/css/tac.css',
};

describe('loader', () => {
  beforeEach(() => {
    resetDom();
  });

  it('isSupported 在浏览器环境为 true', () => {
    expect(isSupported()).toBe(true);
  });

  it('loader=tac：注入 script/link 后可创建实例', async () => {
    const promise = loadTacFactory(BASE);
    const script = document.querySelector<HTMLScriptElement>('script[src="/static/tac/js/tac.js"]');
    const link = document.querySelector<HTMLLinkElement>('link[href="/static/tac/css/tac.css"]');
    expect(script).not.toBeNull();
    expect(link).not.toBeNull();

    (window as unknown as { TAC: unknown }).TAC = FakeTAC;
    link!.dispatchEvent(new Event('load'));
    script!.dispatchEvent(new Event('load'));
    const factory = await promise;
    const config = { requestCaptchaDataUrl: '/c', validCaptchaUrl: '/v', bindEl: document.body };
    const tac = await factory(config, { logoUrl: null });
    expect(tac).toBeInstanceOf(FakeTAC);
    expect((tac as unknown as FakeTAC).config).toBe(config);
    expect((tac as unknown as FakeTAC).style).toEqual({ logoUrl: null });
  });

  it('loader=tac：脚本加载失败 → CaptchaResourceError', async () => {
    const promise = loadTacFactory(BASE);
    const script = document.querySelector<HTMLScriptElement>('script[src="/static/tac/js/tac.js"]')!;
    const link = document.querySelector<HTMLLinkElement>('link[href="/static/tac/css/tac.css"]')!;
    link.dispatchEvent(new Event('load'));
    script.dispatchEvent(new Event('error'));
    await expect(promise).rejects.toBeInstanceOf(CaptchaResourceError);
    await expect(promise).rejects.toMatchObject({ reason: 'resource-load' });
    // 失败后会移除标签，允许下次重试
    expect(document.querySelector('script[src="/static/tac/js/tac.js"]')).toBeNull();
  });

  it('资源只注入一次（自定义 loader 也会缓存）', async () => {
    const scriptLoader = vi.fn(async () => undefined);
    await expect(
      loadTacFactory({ ...BASE, loader: 'load', scriptLoader }),
    ).rejects.toMatchObject({ reason: 'resource-load' });
    await expect(
      loadTacFactory({ ...BASE, loader: 'load', scriptLoader }),
    ).rejects.toMatchObject({ reason: 'resource-load' });
    expect(scriptLoader).toHaveBeenCalledTimes(1);
  });

  it('脚本已存在但未定义 window.TAC → 明确报错', async () => {
    const script = document.createElement('script');
    script.src = '/static/tac/js/tac.js';
    script.setAttribute('data-cikian-captcha', 'script');
    document.head.appendChild(script);
    const promise = loadTacFactory(BASE);
    const link = document.querySelector<HTMLLinkElement>('link[href="/static/tac/css/tac.css"]');
    link?.dispatchEvent(new Event('load'));
    await expect(promise).rejects.toMatchObject({ reason: 'resource-load' });
  });

  it('loader=load：优先 load.min.js，loadTAC 接收 assetBaseUrl', async () => {
    const loadTAC = vi.fn((_dir: string, config: unknown, style?: unknown) => {
      return new FakeTAC(config as Record<string, unknown>, style);
    });
    (window as unknown as { loadTAC: unknown }).loadTAC = loadTAC;
    const factory = await loadTacFactory({ ...BASE, loader: 'load', scriptLoader: async () => undefined });
    const config = { requestCaptchaDataUrl: '/c', validCaptchaUrl: '/v', bindEl: document.body };
    const tac = await factory(config);
    expect(loadTAC).toHaveBeenCalledWith('/static/tac', config, undefined);
    expect(tac).toBeInstanceOf(FakeTAC);
  });

  it('loader=load：缺少 loadTAC 时明确报错', async () => {
    await expect(
      loadTacFactory({ ...BASE, loader: 'load', scriptLoader: async () => undefined }),
    ).rejects.toMatchObject({ reason: 'resource-load' });
  });

  it('loader=auto：页面已有 window.TAC 时不加载任何脚本', async () => {
    (window as unknown as { TAC: unknown }).TAC = FakeTAC;
    const scriptLoader = vi.fn(async () => undefined);
    const factory = await loadTacFactory({ ...BASE, loader: 'auto', scriptLoader });
    expect(scriptLoader).not.toHaveBeenCalled();
    await factory({});
    expect(FakeTAC.instances).toHaveLength(1);
  });

  it('loader=auto：已有 loadTAC 时直接复用', async () => {
    const loadTAC = vi.fn((_dir: string, config: unknown) => new FakeTAC(config as Record<string, unknown>));
    (window as unknown as { loadTAC: unknown }).loadTAC = loadTAC;
    const factory = await loadTacFactory({ ...BASE, loader: 'auto', scriptLoader: async () => undefined });
    await factory({});
    expect(loadTAC).toHaveBeenCalledTimes(1);
  });

  it('自定义 scriptLoader/styleLoader 可注入（不操作 DOM）', async () => {
    const scriptLoader = vi.fn(async () => {
      (window as unknown as { TAC: unknown }).TAC = FakeTAC;
    });
    const styleLoader = vi.fn(async () => undefined);
    const factory = await loadTacFactory({ ...BASE, scriptLoader, styleLoader });
    expect(scriptLoader).toHaveBeenCalledWith('/static/tac/js/tac.js');
    expect(styleLoader).toHaveBeenCalledWith('/static/tac/css/tac.css');
    expect(document.querySelector('script[data-cikian-captcha="script"]')).toBeNull();
    await factory({});
  });

  it('clearTacResourceCache 清理注入的资源与缓存', async () => {
    (window as unknown as { TAC: unknown }).TAC = FakeTAC;
    const script = document.createElement('script');
    script.setAttribute('data-cikian-captcha', 'script');
    document.head.appendChild(script);
    expect(document.querySelector('[data-cikian-captcha]')).not.toBeNull();
    clearTacResourceCache();
    expect(document.querySelector('[data-cikian-captcha]')).toBeNull();
  });
});
