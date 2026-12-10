import { CaptchaResourceError, isSupported, loadTacFactory } from './loader.js';
import { resolveMessages, toTacI18n } from './messages.js';
import type { CaptchaMessages } from './messages.js';
import type {
  CaptchaInstance,
  CaptchaTheme,
  CaptchaWebError,
  CaptchaWebErrorReason,
  CreateCaptchaOptions,
  TacLike,
} from './types.js';

export const DEFAULT_CHALLENGE_URL = '/api/captcha/challenge';
export const DEFAULT_VERIFY_URL = '/api/captcha/verify';
/** 默认使用官方 CDN 的生产资源；宿主可通过 assetBaseUrl 覆盖。 */
export const DEFAULT_ASSET_BASE_URL = 'https://cdn.cap.cikian.cn/assets/tac';

type ResolvedOptions = Required<
  Pick<
    CreateCaptchaOptions,
    | 'challengeUrl'
    | 'verifyUrl'
    | 'assetBaseUrl'
    | 'timeout'
    | 'loader'
    | 'loadUrl'
    | 'tacJsUrl'
    | 'tacCssUrl'
    | 'headers'
    | 'resolveOnClose'
    | 'closeOnMaskClick'
    | 'closeOnEscape'
  >
> &
  Pick<
    CreateCaptchaOptions,
    'type' | 'theme' | 'container' | 'onError' | 'scriptLoader' | 'styleLoader' | 'messages'
  > & { locale: string; tacJsFallbackUrl?: string };

interface Session {
  promise: Promise<string>;
  resolve: (ticket: string) => void;
  reject: (error: CaptchaWebError) => void;
  settled: boolean;
  root?: HTMLDivElement;
  host?: HTMLDivElement;
  tac?: TacLike;
  listeners: Array<() => void>;
  timer?: ReturnType<typeof setTimeout>;
  previousFocus: Element | null;
  options: ResolvedOptions;
  onSettled?: () => void;
}

/**
 * 创建框架无关的验证码实例。
 *
 * ```ts
 * const captcha = createCaptcha({
 *   challengeUrl: '/api/captcha/challenge',
 *   verifyUrl: '/api/captcha/verify',
 * })
 * const ticket = await captcha.open() // 用户完成验证后 resolve
 * ```
 *
 * - 成功判定：verify 响应 `code === 200` 且存在 `data.ticket`；
 * - 普通失败自动 reload（不会 reject）；
 * - 用户关闭默认 reject `{reason:"closed"}`，`resolveOnClose: true` 时 resolve `''`；
 * - SSR 安全：模块导入阶段不访问 window/document。
 */
export function createCaptcha(options: CreateCaptchaOptions = {}): CaptchaInstance {
  const opts = resolveOptions(options);
  let session: Session | null = null;

  return {
    open(): Promise<string> {
      if (session) {
        // 已打开/加载中：复用同一个 Promise（防重复弹出）。
        return session.promise;
      }
      if (!isSupported()) {
        const error = makeError(
          'unsupported',
          '当前环境没有 window/document，验证码只能在浏览器端调用（Nuxt 请使用 <ClientOnly>）',
        );
        reportError(opts, error);
        return Promise.reject(error);
      }
      const current = createSession(opts);
      current.onSettled = () => {
        if (session === current) {
          session = null;
        }
      };
      session = current;
      void start(current);
      return current.promise;
    },

    destroy(): void {
      const current = session;
      if (!current) {
        return;
      }
      finish(current, { error: makeError('destroyed', '验证码实例已销毁') });
    },

    setLocale(locale: string, messages?: Partial<CaptchaMessages>): void {
      if (typeof locale !== 'string' || locale.trim().length === 0) {
        throw new TypeError('[captcha-web] locale 不能为空');
      }
      opts.locale = locale.trim();
      if (messages !== undefined) {
        opts.messages = { ...messages };
      }
    },

    get isOpen(): boolean {
      return session !== null;
    },
  };
}

function resolveOptions(options: CreateCaptchaOptions): ResolvedOptions {
  if (options === null || typeof options !== 'object') {
    throw new TypeError('[captcha-web] createCaptcha 需要传入配置对象');
  }
  const assetBaseUrl = normalizeBaseUrl(
    options.assetBaseUrl ?? options.tacDir ?? DEFAULT_ASSET_BASE_URL,
  );
  const challengeUrl = requireUrlLike(options.challengeUrl, DEFAULT_CHALLENGE_URL, 'challengeUrl');
  const verifyUrl = requireUrlLike(options.verifyUrl, DEFAULT_VERIFY_URL, 'verifyUrl');
  const timeout = options.timeout ?? 0;
  if (!Number.isFinite(timeout) || timeout < 0) {
    throw new TypeError('[captcha-web] timeout 必须是非负数（毫秒，0 表示不限制）');
  }
  const loader = options.loader ?? 'tac';
  if (loader !== 'auto' && loader !== 'load' && loader !== 'tac') {
    throw new TypeError('[captcha-web] loader 只能是 auto / load / tac');
  }
  const tacJsUrl = options.tacJsUrl ?? `${assetBaseUrl}/js/tac.min.js`;
  return {
    challengeUrl,
    verifyUrl,
    assetBaseUrl,
    timeout,
    loader,
    loadUrl: options.loadUrl ?? `${assetBaseUrl}/load.min.js`,
    tacJsUrl,
    tacJsFallbackUrl: options.tacJsUrl === undefined ? `${assetBaseUrl}/js/tac.js` : undefined,
    tacCssUrl: options.tacCssUrl ?? `${assetBaseUrl}/css/tac.css`,
    headers: { ...(options.headers ?? {}) },
    resolveOnClose: options.resolveOnClose === true,
    closeOnMaskClick: options.closeOnMaskClick !== false,
    closeOnEscape: options.closeOnEscape !== false,
    type: options.type,
    locale: options.locale ?? 'zh-CN',
    messages: options.messages,
    theme: options.theme,
    container: options.container,
    onError: options.onError,
    scriptLoader: options.scriptLoader,
    styleLoader: options.styleLoader,
  };
}

function createSession(options: ResolvedOptions): Session {
  let resolveFn: (ticket: string) => void = () => undefined;
  let rejectFn: (error: CaptchaWebError) => void = () => undefined;
  const promise = new Promise<string>((resolve, reject) => {
    resolveFn = resolve;
    rejectFn = reject;
  });
  return {
    promise,
    resolve: resolveFn,
    reject: rejectFn,
    settled: false,
    listeners: [],
    previousFocus: null,
    options,
  };
}

async function start(session: Session): Promise<void> {
  const opts = session.options;
  try {
    session.previousFocus = typeof document === 'undefined' ? null : document.activeElement;
    mountOverlay(session);
    attachListeners(session);
    if (opts.timeout > 0) {
      session.timer = setTimeout(() => {
        finish(session, {
          error: makeError('timeout', `验证码在 ${opts.timeout}ms 内未完成，已自动关闭`),
        });
      }, opts.timeout);
    }

    const factory = await loadTacFactory({
      assetBaseUrl: opts.assetBaseUrl,
      loader: opts.loader,
      loadUrl: opts.loadUrl,
      tacJsUrl: opts.tacJsUrl,
      tacJsFallbackUrl: opts.tacJsFallbackUrl,
      tacCssUrl: opts.tacCssUrl,
      scriptLoader: opts.scriptLoader,
      styleLoader: opts.styleLoader,
    });
    if (session.settled) {
      return;
    }

    const config = buildTacConfig(session);
    const tac = await factory(config, resolveTacTheme(session.options));
    if (session.settled) {
      safeDestroyTac(tac);
      return;
    }
    session.tac = tac;
    applyCompatibilityPatches(session, tac);
    if (typeof tac.init !== 'function') {
      finish(session, { error: makeError('init-failed', 'tac 实例缺少 init() 方法') });
      return;
    }
    tac.init();
    if (!session.settled) {
      focusHost(session);
    }
  } catch (error) {
    finish(session, { error: toWebError(error, 'resource-load') });
  }
}

function buildTacConfig(session: Session): Record<string, unknown> {  const opts = session.options;
  return {
    bindEl: session.host,
    requestCaptchaDataUrl: opts.challengeUrl,
    validCaptchaUrl: opts.verifyUrl,
    requestHeaders: { ...opts.headers },
    validSuccess: (response: unknown, _captcha: unknown, tac: TacLike) => {
      handleTacSuccess(session, response, tac);
    },
    validFail: (_response: unknown, _captcha: unknown, tac: TacLike) => {
      reloadTac(session, tac);
    },
    btnCloseFun: () => {
      closeByUser(session, 'button');
    },
    btnRefreshFun: (_element: unknown, tac: TacLike) => {
      reloadTac(session, tac);
    },
  };
}

function resolveTacTheme(options: ResolvedOptions): CaptchaTheme {
  const messages = resolveMessages(options.locale, options.messages);
  // 显式 theme.i18n 优先级最高，方便高级用户覆盖单个 tac 原始键。
  return {
    ...(options.theme ?? {}),
    i18n: { ...toTacI18n(messages), ...(options.theme?.i18n ?? {}) },
  };
}

/**
 * 兼容层：
 * 1. tac 自身不发送 `type`，通过 requestChain 注入；
 * 2. challenge 失败/网络错误时 fail-closed（tac 内部未捕获，避免悬挂且给出明确错误）；
 * 3. verify 网络错误时自动 reload（tac 内部 catch 存在 res 未定义的历史问题）。
 */
function applyCompatibilityPatches(session: Session, tac: TacLike): void {
  const config = tac.config;
  if (!config || typeof config !== 'object') {
    return;
  }
  const opts = session.options;
  const type = opts.type;

  if (type && typeof config.addRequestChain === 'function') {
    try {
      config.addRequestChain({
        preRequest: (kind: unknown, param: unknown) => {
          if (kind === 'requestCaptchaData' && param && typeof param === 'object') {
            const payload = param as { data?: Record<string, unknown> };
            payload.data = payload.data ?? {};
            payload.data.type = type;
          }
          return true;
        },
      });
    } catch {
      // 旧版本 tac 不支持 requestChain：忽略，服务端将使用 defaultType。
    }
  }

  if (typeof config.requestCaptchaData === 'function') {
    const originalRequest = config.requestCaptchaData.bind(config);
    config.requestCaptchaData = async () => {
      try {
        const response = await originalRequest();
        const code =
          response && typeof response === 'object'
            ? (response as { code?: unknown }).code
            : undefined;
        if (code !== 200) {
          finish(session, {
            error: makeError(
              'challenge-failed',
              '获取验证码失败（challenge 接口返回异常），请稍后重试',
              typeof code === 'number' ? code : undefined,
            ),
          });
          return await never();
        }
        return response;
      } catch (error) {
        finish(session, { error: toWebError(error, 'challenge-failed') });
        return await never();
      }
    };
  }

  if (typeof config.validCaptcha === 'function') {
    const originalValid = config.validCaptcha.bind(config);
    config.validCaptcha = (...args: unknown[]) => {
      const result = originalValid(...args) as Promise<unknown> | unknown;
      if (result && typeof (result as Promise<unknown>).catch === 'function') {
        void (result as Promise<unknown>).catch(() => {
          // verify 网络失败：重新拉取 challenge，而不是静默放行。
          reloadTac(session, tac);
        });
      }
      return result;
    };
  }
}

function handleTacSuccess(session: Session, response: unknown, tac: TacLike): void {
  if (session.settled) {
    return;
  }
  if (!response || typeof response !== 'object') {
    finish(session, { error: makeError('init-failed', 'verify 接口返回了非对象响应') });
    return;
  }
  const record = response as { code?: unknown; data?: unknown };
  if (record.code !== 200) {
    reloadTac(session, tac);
    return;
  }
  const data = record.data;
  const ticket =
    data && typeof data === 'object' ? (data as { ticket?: unknown }).ticket : undefined;
  if (typeof ticket !== 'string' || ticket.length === 0) {
    finish(session, {
      error: makeError(
        'ticket-missing',
        '验证成功但响应缺少 data.ticket，请确认后端使用 @cikian/captcha-client 适配器签发 ticket',
      ),
    });
    return;
  }
  finish(session, { ticket });
}

function reloadTac(session: Session, tac: TacLike): void {
  if (session.settled) {
    return;
  }
  try {
    if (typeof tac.reloadCaptcha === 'function') {
      tac.reloadCaptcha();
      return;
    }
    if (typeof tac.init === 'function') {
      tac.init();
    }
  } catch (error) {
    finish(session, { error: toWebError(error, 'init-failed') });
  }
}

function closeByUser(session: Session, trigger: 'button' | 'escape' | 'mask'): void {
  if (session.settled) {
    return;
  }
  if (session.options.resolveOnClose) {
    finish(session, { ticket: '' });
    return;
  }
  finish(session, {
    error: { ...makeError('closed', '用户关闭了验证码'), trigger },
  });
}

function mountOverlay(session: Session): void {
  const doc = document;
  const root = doc.createElement('div');
  root.className = 'cikian-captcha-mask';
  root.setAttribute('data-cikian-captcha', 'overlay');
  root.setAttribute('role', 'dialog');
  root.setAttribute('aria-modal', 'true');
  root.style.cssText =
    'position:fixed;inset:0;z-index:2147483000;display:flex;align-items:center;justify-content:center;' +
    'background:rgba(0,0,0,0.45);';

  const host = doc.createElement('div');
  host.className = 'cikian-captcha-panel';
  host.setAttribute('tabindex', '-1');
  host.style.cssText = 'position:relative;z-index:1;';
  const messages = resolveMessages(session.options.locale, session.options.messages);
  root.setAttribute('aria-label', messages.overlayLabel);
  root.setAttribute('lang', session.options.locale);
  root.appendChild(host);

  const mount = resolveContainer(session.options.container);
  mount.appendChild(root);
  session.root = root;
  session.host = host;
}

function attachListeners(session: Session): void {
  const doc = document;
  const root = session.root;
  if (!root) {
    return;
  }
  const onKeyDown = (event: KeyboardEvent): void => {
    if (session.options.closeOnEscape && event.key === 'Escape') {
      event.preventDefault();
      closeByUser(session, 'escape');
      return;
    }
    if (event.key === 'Tab') {
      trapFocus(root, session.host, event);
    }
  };
  const onMaskClick = (event: MouseEvent): void => {
    if (session.options.closeOnMaskClick && event.target === root) {
      closeByUser(session, 'mask');
    }
  };
  doc.addEventListener('keydown', onKeyDown, true);
  root.addEventListener('click', onMaskClick);
  session.listeners.push(
    () => doc.removeEventListener('keydown', onKeyDown, true),
    () => root.removeEventListener('click', onMaskClick),
  );
}

function trapFocus(root: HTMLDivElement, host: HTMLDivElement | undefined, event: KeyboardEvent): void {
  const focusables = Array.from(
    root.querySelectorAll<HTMLElement>(
      'a[href],button:not([disabled]),input:not([disabled]),select:not([disabled]),' +
        'textarea:not([disabled]),[tabindex]:not([tabindex="-1"])',
    ),
  );
  if (focusables.length === 0) {
    event.preventDefault();
    focusHost({ host, settled: false });
    return;
  }
  const first = focusables[0]!;
  const last = focusables[focusables.length - 1]!;
  const active = document.activeElement;
  if (event.shiftKey) {
    if (active === first || !root.contains(active)) {
      event.preventDefault();
      last.focus();
    }
  } else if (active === last || !root.contains(active)) {
    event.preventDefault();
    first.focus();
  }
}

function focusHost(session: Pick<Session, 'host' | 'settled'>): void {
  if (session.settled) {
    return;
  }
  try {
    session.host?.focus({ preventScroll: true });
  } catch {
    // 忽略 focus 失败（部分环境不支持 options）。
  }
}

function resolveContainer(container: string | HTMLElement | undefined): Element {
  const doc = document;
  if (typeof container === 'string' && container.length > 0) {
    try {
      const found = doc.querySelector(container);
      if (found) {
        return found;
      }
    } catch {
      // 非法选择器：回退 body。
    }
  } else if (container && typeof container === 'object' && typeof container.nodeType === 'number') {
    return container;
  }
  return doc.body ?? doc.documentElement;
}

function finish(
  session: Session,
  outcome: { ticket: string } | { error: CaptchaWebError },
): void {
  if (session.settled) {
    return;
  }
  session.settled = true;
  cleanupSession(session);
  if ('ticket' in outcome) {
    session.resolve(outcome.ticket);
    return;
  }
  reportError(session.options, outcome.error);
  session.reject(outcome.error);
}

function cleanupSession(session: Session): void {
  if (session.timer) {
    clearTimeout(session.timer);
    session.timer = undefined;
  }
  for (const remove of session.listeners.splice(0)) {
    try {
      remove();
    } catch {
      // 忽略单个监听器清理失败。
    }
  }
  if (session.tac) {
    safeDestroyTac(session.tac);
    session.tac = undefined;
  }
  if (session.root?.parentNode) {
    session.root.parentNode.removeChild(session.root);
  }
  session.root = undefined;
  session.host = undefined;
  restoreFocus(session.previousFocus);
  session.previousFocus = null;
  const onSettled = session.onSettled;
  session.onSettled = undefined;
  onSettled?.();
}

function safeDestroyTac(tac: TacLike): void {
  try {
    if (typeof tac.destroyWindow === 'function') {
      tac.destroyWindow();
    } else if (typeof tac.destroy === 'function') {
      tac.destroy();
    }
  } catch {
    // 清理失败不影响最终结果。
  }
}

function restoreFocus(previousFocus: Element | null): void {
  if (!previousFocus || previousFocus === document.body) {
    return;
  }
  const element = previousFocus as HTMLElement;
  if (typeof element.focus !== 'function') {
    return;
  }
  if ('isConnected' in element && !element.isConnected) {
    return;
  }
  try {
    element.focus({ preventScroll: true });
  } catch {
    // 忽略 focus 失败。
  }
}

function reportError(options: ResolvedOptions, error: CaptchaWebError): void {
  if (error.reason === 'closed' || error.reason === 'destroyed' || !options.onError) {
    return;
  }
  try {
    options.onError(error);
  } catch {
    // onError 自身异常不影响流程。
  }
}

function toWebError(error: unknown, fallbackReason: CaptchaWebErrorReason): CaptchaWebError {
  if (error instanceof CaptchaResourceError) {
    return {
      reason: 'resource-load',
      message: error.message,
      ...(error.detail === undefined ? {} : { detail: error.detail }),
    };
  }
  const record = typeof error === 'object' && error !== null ? (error as Record<string, unknown>) : null;
  if (record && isErrorReason(record.reason)) {
    return {
      reason: record.reason,
      message: typeof record.message === 'string' ? record.message : fallbackReason,
      ...(typeof record.code === 'number' ? { code: record.code } : {}),
    };
  }
  return {
    reason: fallbackReason,
    message: error instanceof Error ? safeMessage(error.message) : '验证码初始化失败',
  };
}

function safeMessage(message: string): string {
  return message.replace(/[\r\n\t]+/g, ' ').slice(0, 200);
}

function makeError(
  reason: CaptchaWebErrorReason,
  message: string,
  code?: number,
): CaptchaWebError {
  return { reason, message, ...(code === undefined ? {} : { code }) };
}

function isErrorReason(value: unknown): value is CaptchaWebErrorReason {
  return (
    value === 'closed' ||
    value === 'unsupported' ||
    value === 'resource-load' ||
    value === 'timeout' ||
    value === 'destroyed' ||
    value === 'ticket-missing' ||
    value === 'challenge-failed' ||
    value === 'init-failed'
  );
}

function never(): Promise<never> {
  return new Promise<never>(() => undefined);
}

function normalizeBaseUrl(value: string): string {
  const trimmed = value.trim();
  if (trimmed.length === 0) {
    throw new TypeError('[captcha-web] assetBaseUrl 不能为空');
  }
  return trimmed.replace(/\/+$/, '');
}

function requireUrlLike(value: string | undefined, fallback: string, name: string): string {
  const resolved = value ?? fallback;
  if (typeof resolved !== 'string' || resolved.trim().length === 0) {
    throw new TypeError(`[captcha-web] ${name} 不能为空`);
  }
  return resolved;
}

export type { CaptchaTheme };
