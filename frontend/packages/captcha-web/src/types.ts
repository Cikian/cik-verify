/**
 * @cikian/captcha-web 公共类型。
 *
 * 契约见 docs/接口文档/SDK契约文档-v1.md §4。
 */

import type { CaptchaMessages } from './messages.js';

export type CaptchaType = 'SLIDER' | 'ROTATE' | 'CONCAT' | 'WORD_IMAGE_CLICK' | 'POW';

/** 主题/样式透传（字段与官方 tac 的 style 配置一致，未知字段原样透传）。 */
export interface CaptchaTheme {
  /** logo 图片地址；传 `null` 表示隐藏 logo。 */
  logoUrl?: string | null;
  /** 背景图地址。 */
  bgUrl?: string;
  /** 滑块按钮图片地址。 */
  btnUrl?: string;
  /** 滑轨颜色。 */
  moveTrackMaskBgColor?: string;
  /** 滑轨边框颜色。 */
  moveTrackMaskBorderColor?: string;
  /** 国际化文案（如 tips_error、tips_4001）。 */
  i18n?: Record<string, string>;
  [key: string]: unknown;
}

/** 资源加载模式。 */
export type CaptchaLoaderMode = 'auto' | 'load' | 'tac';

/** createCaptcha 配置。 */
export interface CreateCaptchaOptions {
  /** 下游项目自己的 challenge 接口，默认 `/api/captcha/challenge`。 */
  challengeUrl?: string;
  /** 下游项目自己的 verify 接口，默认 `/api/captcha/verify`。 */
  verifyUrl?: string;
  /** 验证码类型；省略则使用服务端 defaultType。 */
  type?: CaptchaType | string;
  /**
   * 弹窗 `lang`/`aria-label` 使用的语言，默认 `zh-CN`。
   * 注意：locale 不会自动切换文案；文案由 `messages` 提供，未提供时回退中文。
   */
  locale?: string;
  /**
   * 覆盖内置文案；只需传需要改的字段，未提供/空字符串的字段回退默认中文。
   * 需要英文时显式传入 `enUSMessages` 或宿主的英文翻译。
   */
  messages?: Partial<CaptchaMessages>;
  /**
   * tac 静态资源目录地址（包含 `js/tac.min.js`、`css/tac.css`），
   * 默认已内置官方 CDN；只有自托管/私有 CDN 时才需要覆盖。
   */
  assetBaseUrl?: string;
  /** @deprecated 与 `assetBaseUrl` 等价，后续版本将移除；同时存在时以 `assetBaseUrl` 为准。 */
  tacDir?: string;
  /** tac 主题/样式配置，原样透传。 */
  theme?: CaptchaTheme;
  /** 整体流程超时（毫秒），默认 `0`（不限制，交给用户操作）。 */
  timeout?: number;
  /**
   * 资源加载模式：
   * - `tac`（默认）：直接注入 `js/tac.min.js`，失败回退 `js/tac.js`；
   * - `auto`：优先使用页面已有的 `window.TAC` / `loadTAC`，否则尝试 `load.min.js` 再回退直接脚本；
   * - `load`：只使用 `load.min.js`。
   */
  loader?: CaptchaLoaderMode;
  /** 显式覆盖 `load.min.js` 地址（默认 `{assetBaseUrl}/load.min.js`）。 */
  loadUrl?: string;
  /** 显式覆盖 `tac/js/tac.js` 地址（默认 `{assetBaseUrl}/js/tac.js`）。 */
  tacJsUrl?: string;
  /** 显式覆盖 `tac/css/tac.css` 地址（默认 `{assetBaseUrl}/css/tac.css`）。 */
  tacCssUrl?: string;
  /** challenge/verify 请求的额外请求头（透传给 tac，例如 CSRF token）。 */
  headers?: Record<string, string>;
  /** 用户主动关闭时 resolve 空字符串；默认 false（reject `{reason:"closed"}`）。 */
  resolveOnClose?: boolean;
  /** 点击遮罩关闭，默认 true。 */
  closeOnMaskClick?: boolean;
  /** ESC 关闭，默认 true。 */
  closeOnEscape?: boolean;
  /** 自定义挂载父元素（选择器或 DOM 元素）；默认挂到 `document.body`。 */
  container?: string | HTMLElement;
  /**
   * 致命错误回调（资源加载失败、超时、verify 响应缺少 ticket 等）。
   * 普通 verify 失败会自动 reload，不会触发该回调。
   */
  onError?: (error: CaptchaWebError) => void;
  /** 高级/测试用：自定义脚本加载器（不注入 `<script>`）。 */
  scriptLoader?: (url: string) => Promise<void>;
  /** 高级/测试用：自定义样式加载器。 */
  styleLoader?: (url: string) => Promise<void>;
}

/** 失败原因。 */
export type CaptchaWebErrorReason =
  | 'closed'
  | 'unsupported'
  | 'resource-load'
  | 'timeout'
  | 'destroyed'
  | 'ticket-missing'
  | 'challenge-failed'
  | 'init-failed';

/** 统一错误对象（plain object，可直接 reject/序列化；不包含 track/body）。 */
export interface CaptchaWebError {
  reason: CaptchaWebErrorReason;
  message: string;
  /** 业务/服务端 code（如有）。 */
  code?: number;
  /** 触发关闭的方式（仅 reason=closed 时有值）。 */
  trigger?: 'button' | 'escape' | 'mask' | 'api';
  /** 底层错误摘要（已脱敏，不包含 track/body）。 */
  detail?: string;
}

/** createCaptcha() 返回的实例。 */
export interface CaptchaInstance {
  /** 打开验证码；成功 resolve 一次性 ticket。 */
  open(): Promise<string>;
  /**
   * 更新下一次打开的文案语言/覆盖项；已打开的弹窗不受影响。
   * 传 `messages` 会整体替换；不传则保留上一次文案。恢复默认中文可传 `setLocale('zh-CN', {})`。
   */
  setLocale(locale: string, messages?: Partial<CaptchaMessages>): void;
  /** 立即关闭并清理（不销毁已注入的静态资源，后续可再次 open）。 */
  destroy(): void;
  /** 是否正在加载/展示。 */
  readonly isOpen: boolean;
}

/** 内部 tac 实例的最小结构（避免硬依赖官方包的类型）。 */
export interface TacLike {
  config?: TacConfigLike;
  init?: () => unknown;
  reloadCaptcha?: () => unknown;
  destroyWindow?: () => unknown;
  destroy?: () => unknown;
  [key: string]: unknown;
}

export interface TacConfigLike {
  addRequestChain?: (chain: { preRequest?: (...args: unknown[]) => unknown }) => unknown;
  requestCaptchaData?: () => Promise<unknown>;
  validCaptcha?: (...args: unknown[]) => unknown;
  [key: string]: unknown;
}

export type { CaptchaMessages };
