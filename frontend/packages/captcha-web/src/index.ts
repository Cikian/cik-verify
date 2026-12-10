/**
 * @cikian/captcha-web —— 框架无关的浏览器验证码封装。
 *
 * 契约见 docs/接口文档/SDK契约文档-v1.md §4。
 */

export {
  createCaptcha,
  DEFAULT_ASSET_BASE_URL,
  DEFAULT_CHALLENGE_URL,
  DEFAULT_VERIFY_URL,
} from './core.js';
export { clearTacResourceCache, isSupported } from './loader.js';
export {
  DEFAULT_LOCALE,
  enUSMessages,
  getBuiltinMessages,
  normalizeLocale,
  resolveMessages,
  toTacI18n,
  zhCNMessages,
} from './messages.js';
export type { CaptchaMessages } from './messages.js';
export type {
  CaptchaInstance,
  CaptchaLoaderMode,
  CaptchaTheme,
  CaptchaType,
  CaptchaWebError,
  CaptchaWebErrorReason,
  CreateCaptchaOptions,
} from './types.js';
