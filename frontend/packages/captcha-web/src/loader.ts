import type { CaptchaTheme, TacConfigLike, TacLike } from './types.js';

/** 资源加载失败错误（由 core 统一转换为 CaptchaWebError）。 */
export class CaptchaResourceError extends Error {
  override readonly name = 'CaptchaResourceError';
  readonly reason = 'resource-load' as const;
  readonly detail?: string;

  constructor(message: string, detail?: string) {
    super(message);
    if (detail !== undefined) {
      this.detail = detail;
    }
  }
}

export interface TacLoaderOptions {
  assetBaseUrl: string;
  loader: 'auto' | 'load' | 'tac';
  loadUrl: string;
  tacJsUrl: string;
  tacJsFallbackUrl?: string;
  tacCssUrl: string;
  scriptLoader?: (url: string) => Promise<void>;
  styleLoader?: (url: string) => Promise<void>;
}

export type TacFactory = (config: unknown, style?: unknown) => Promise<TacLike> | TacLike;

interface TacGlobalWindow {
  TAC?: new (config: unknown, style?: unknown) => TacLike;
  loadTAC?: (tacDir: string, config: unknown, style?: unknown) => unknown;
  initTAC?: (tacDir: string, config: unknown, style?: unknown) => unknown;
}

// 资源只在浏览器中注入一次；重复 open/多实例复用同一份脚本与样式。
const injectedScripts = new Map<string, Promise<void>>();
const injectedStyles = new Map<string, Promise<void>>();

/** 是否处于可运行 DOM 的环境（SSR 安全的探测函数）。 */
export function isSupported(): boolean {
  return (
    typeof window !== 'undefined' &&
    typeof document !== 'undefined' &&
    typeof document.createElement === 'function'
  );
}

function getWindow(): (Window & TacGlobalWindow) | undefined {
  return typeof window === 'undefined' ? undefined : (window as Window & TacGlobalWindow);
}

function getDocument(): Document | undefined {
  return typeof document === 'undefined' ? undefined : document;
}

/**
 * 加载 tac 并返回「创建 tac 实例」的工厂。
 *
 * 兼容两种官方 API：
 * 1. `load.min.js` 暴露 `window.loadTAC`（兼容旧版 `window.initTAC`），
 *    签名 `(tacDir, config, style) => TAC | Promise<TAC>`；
 * 2. 直接引入 `tac/js/tac.js` 后使用 `new window.TAC(config, style)`。
 *
 * 重复调用会复用已注入的脚本（模块级缓存），不会重复加载。
 */
export async function loadTacFactory(options: TacLoaderOptions): Promise<TacFactory> {
  const win = getWindow();
  if (!win || !isSupported()) {
    throw new CaptchaResourceError('当前环境不支持 DOM，无法加载 tac（SSR 请在浏览器端调用 open()）');
  }

  const existingLoadFn = getLoadFn(win);
  const existingTac = typeof win.TAC === 'function' ? win.TAC : undefined;
  const mode = options.loader;

  if (mode === 'tac') {
    return ensureDirectFactory(win, options);
  }

  if (mode === 'load') {
    if (!existingLoadFn) {
      await ensureScript(options.loadUrl, options.scriptLoader);
    }
    return createLoadModeFactory(win, options);
  }

  // auto：页面已引入的优先复用。
  if (existingTac) {
    return ensureDirectFactory(win, options);
  }
  if (existingLoadFn) {
    return createLoadModeFactory(win, options);
  }

  // auto 且两者都不存在：先尝试 load.min.js，失败再回退到直接注入 tac.js。
  try {
    await ensureScript(options.loadUrl, options.scriptLoader);
  } catch {
    // 忽略并回退；最终错误由后续步骤给出。
  }
  if (getLoadFn(win)) {
    return createLoadModeFactory(win, options);
  }
  return ensureDirectFactory(win, options);
}

async function ensureDirectFactory(
  win: Window & TacGlobalWindow,
  options: TacLoaderOptions,
): Promise<TacFactory> {
  if (typeof win.TAC !== 'function') {
    // 样式失败不阻塞（最多是无样式），脚本失败必须明确报错；两者并行注入，避免阻塞首屏。
    const stylePromise = ensureStyle(options.tacCssUrl, options.styleLoader);
    try {
      await ensureScript(options.tacJsUrl, options.scriptLoader);
    } catch (error) {
      if (!options.tacJsFallbackUrl) {
        throw error;
      }
      await ensureScript(options.tacJsFallbackUrl, options.scriptLoader);
    }
    // 首个脚本可能加载成功但未暴露 TAC（例如非官方文件），再尝试本地/自托管备用文件名。
    if (typeof win.TAC !== 'function' && options.tacJsFallbackUrl) {
      await ensureScript(options.tacJsFallbackUrl, options.scriptLoader);
    }
    await stylePromise;
  }
  const Tac = win.TAC;
  if (typeof Tac !== 'function') {
    throw new CaptchaResourceError(
      `tac 脚本已加载但未找到 window.TAC，请检查 ${options.tacJsUrl} 是否为官方 tac.js`,
    );
  }
  return (config: unknown, style?: unknown) => new Tac(config, style);
}

function createLoadModeFactory(
  win: Window & TacGlobalWindow,
  options: TacLoaderOptions,
): TacFactory {
  const loadFn = getLoadFn(win);
  if (!loadFn) {
    throw new CaptchaResourceError(
      `未能从 ${options.loadUrl} 获取 window.loadTAC / window.initTAC`,
    );
  }
  return async (config: unknown, style?: unknown) => {
    const created = await Promise.resolve(
      loadFn(options.assetBaseUrl, config, style) as TacLike | Promise<TacLike> | undefined,
    );
    if (isTacLike(created)) {
      return created;
    }
    if (typeof win.TAC === 'function') {
      return new win.TAC(config, style);
    }
    throw new CaptchaResourceError('loadTAC 未返回有效 tac 实例，且页面中不存在 window.TAC');
  };
}

function getLoadFn(
  win: Window & TacGlobalWindow,
): ((tacDir: string, config: unknown, style?: unknown) => unknown) | undefined {
  if (typeof win.loadTAC === 'function') {
    return win.loadTAC.bind(win);
  }
  if (typeof win.initTAC === 'function') {
    return win.initTAC.bind(win);
  }
  return undefined;
}

function isTacLike(value: unknown): value is TacLike {
  return typeof value === 'object' && value !== null && typeof (value as TacLike).init === 'function';
}

function ensureScript(url: string, loader?: (url: string) => Promise<void>): Promise<void> {
  if (loader) {
    const key = `custom:${url}`;
    return memoize(injectedScripts, key, async () => {
      try {
        await loader(url);
      } catch (error) {
        throw new CaptchaResourceError(
          `tac 脚本加载失败：${url}`,
          error instanceof Error ? error.message : undefined,
        );
      }
    });
  }
  const doc = getDocument();
  if (!doc) {
    return Promise.reject(new CaptchaResourceError('当前环境不存在 document'));
  }
  if (doc.querySelector(`script[src="${cssEscape(url)}"]`)) {
    return Promise.resolve();
  }
  return memoize(injectedScripts, url, () => injectScript(doc, url));
}

function ensureStyle(url: string, loader?: (url: string) => Promise<void>): Promise<void> {
  if (loader) {
    const key = `custom:${url}`;
    return memoize(injectedStyles, key, async () => {
      try {
        await loader(url);
      } catch (error) {
        throw new CaptchaResourceError(
          `tac 样式加载失败：${url}`,
          error instanceof Error ? error.message : undefined,
        );
      }
    }).catch(() => undefined);
  }
  const doc = getDocument();
  if (!doc) {
    return Promise.resolve();
  }
  if (doc.querySelector(`link[href="${cssEscape(url)}"]`)) {
    return Promise.resolve();
  }
  return memoize(injectedStyles, url, () => injectStyle(doc, url));
}

function memoize(
  cache: Map<string, Promise<void>>,
  key: string,
  factory: () => Promise<void>,
): Promise<void> {
  const existing = cache.get(key);
  if (existing) {
    return existing;
  }
  const promise = factory().catch((error: unknown) => {
    // 失败后允许下次重试。
    cache.delete(key);
    throw error;
  });
  cache.set(key, promise);
  return promise;
}

function injectScript(doc: Document, url: string): Promise<void> {
  return new Promise<void>((resolve, reject) => {
    const script = doc.createElement('script');
    script.src = url;
    script.async = true;
    script.setAttribute('data-cikian-captcha', 'script');
    const cleanup = (): void => {
      script.removeEventListener('load', onLoad);
      script.removeEventListener('error', onError);
    };
    const onLoad = (): void => {
      cleanup();
      resolve();
    };
    const onError = (): void => {
      cleanup();
      script.remove();
      reject(new CaptchaResourceError(`tac 脚本加载失败：${url}`));
    };
    script.addEventListener('load', onLoad);
    script.addEventListener('error', onError);
    (doc.head ?? doc.body).appendChild(script);
  });
}

function injectStyle(doc: Document, url: string): Promise<void> {
  return new Promise<void>((resolve) => {
    const link = doc.createElement('link');
    link.rel = 'stylesheet';
    link.href = url;
    link.setAttribute('data-cikian-captcha', 'style');
    const cleanup = (): void => {
      link.removeEventListener('load', done);
      link.removeEventListener('error', done);
    };
    const done = (): void => {
      cleanup();
      // 样式加载失败不阻塞功能（最多是无样式），但仍允许后续重试。
      resolve();
    };
    link.addEventListener('load', done);
    link.addEventListener('error', done);
    (doc.head ?? doc.body).appendChild(link);
  });
}

function cssEscape(value: string): string {
  return value.replace(/\\/g, '\\\\').replace(/"/g, '\\"');
}

/** 仅供测试/调试：清空资源缓存并移除本包注入的 script/link。 */
export function clearTacResourceCache(): void {
  injectedScripts.clear();
  injectedStyles.clear();
  const doc = getDocument();
  if (doc) {
    for (const node of Array.from(doc.querySelectorAll('[data-cikian-captcha]'))) {
      node.remove();
    }
  }
}
