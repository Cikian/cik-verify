/**
 * 验证码弹窗内置文案。
 *
 * 默认中文；宿主通过 `messages` 传入自己的翻译，缺失字段回退中文。
 * `locale` 只影响弹窗的 `lang`/`aria-label`，不会自动切换文案。
 */
export interface CaptchaMessages {
  /** 验证成功，`%s` 会替换为耗时秒数。 */
  tipsSuccess: string;
  /** 普通验证失败。 */
  tipsError: string;
  /** 验证码已失效（如 4000/4001）。 */
  tipsExpired: string;
  /** 网络异常。 */
  tipsNetworkError: string;
  sliderTitle: string;
  concatTitle: string;
  rotateTitle: string;
  imageClickTitle: string;
  imageClickConfirm: string;
  powTitle: string;
  powLoading: string;
  disabledTitle: string;
  closeTitle: string;
  refreshTitle: string;
  /** 弹窗容器的 aria-label。 */
  overlayLabel: string;
}

export const DEFAULT_LOCALE = 'zh-CN';

export const zhCNMessages: CaptchaMessages = {
  tipsSuccess: '验证成功，耗时%s秒',
  tipsError: '验证失败，请重新尝试!',
  tipsExpired: '验证码已失效，请重新验证',
  tipsNetworkError: '网络异常，请稍后重试',
  sliderTitle: '拖动滑块完成拼图',
  concatTitle: '拖动滑块完成拼图',
  rotateTitle: '拖动滑块完成拼图',
  imageClickTitle: '请依次点击:',
  imageClickConfirm: '确定',
  powTitle: '安全验证',
  powLoading: '正在验证中...',
  disabledTitle: '验证码已关闭',
  closeTitle: '关闭验证码',
  refreshTitle: '刷新验证码',
  overlayLabel: '安全验证',
};

export const enUSMessages: CaptchaMessages = {
  tipsSuccess: 'Verified in %s s',
  tipsError: 'Verification failed, please try again.',
  tipsExpired: 'The challenge has expired, please try again.',
  tipsNetworkError: 'Network error, please try again later.',
  sliderTitle: 'Drag the slider to fit the puzzle',
  concatTitle: 'Drag the slider to restore the image',
  rotateTitle: 'Drag the slider to rotate the image',
  imageClickTitle: 'Click the characters in order:',
  imageClickConfirm: 'Confirm',
  powTitle: 'Security check',
  powLoading: 'Verifying...',
  disabledTitle: 'Verification is unavailable',
  closeTitle: 'Close verification',
  refreshTitle: 'Refresh challenge',
  overlayLabel: 'Security verification',
};

/**
 * 以默认中文为兜底，仅应用宿主明确提供的文案。
 *
 * - `locale` 只影响弹窗 `lang` / `aria-label`，不会自动切换为英文；
 * - 宿主需要英文时显式传入 `messages: enUSMessages` 或其翻译结果；
 * - 宿主翻译文件缺少的字段（undefined/空字符串）保持中文默认值。
 */
export function resolveMessages(
  _locale: string | undefined,
  overrides?: Partial<CaptchaMessages>,
): CaptchaMessages {
  const result: CaptchaMessages = { ...zhCNMessages };
  if (!overrides) {
    return result;
  }
  for (const key of Object.keys(result) as Array<keyof CaptchaMessages>) {
    const value = overrides[key];
    if (typeof value === 'string' && value.trim().length > 0) {
      result[key] = value;
    }
  }
  return result;
}

/** 将宿主文案映射为 tac 的 style.i18n 键。 */
export function toTacI18n(messages: CaptchaMessages): Record<string, string> {
  return {
    tips_success: messages.tipsSuccess,
    tips_error: messages.tipsError,
    tips_4001: messages.tipsExpired,
    tips_network_error: messages.tipsNetworkError,
    slider_title: messages.sliderTitle,
    concat_title: messages.concatTitle,
    rotate_title: messages.rotateTitle,
    image_click_title: messages.imageClickTitle,
    image_click_confirm: messages.imageClickConfirm,
    pow_title: messages.powTitle,
    pow_loading: messages.powLoading,
    disable_title: messages.disabledTitle,
    close_title: messages.closeTitle,
    refresh_title: messages.refreshTitle,
  };
}

export function normalizeLocale(locale: string | undefined): string {
  if (!locale || locale.trim().length === 0) {
    return DEFAULT_LOCALE;
  }
  return locale.trim();
}

/** 显式获取内置英文文案（需要英文时传入 `messages: enUSMessages`）。 */
export function getBuiltinMessages(locale: string): CaptchaMessages {
  return normalizeLocale(locale).toLowerCase().startsWith('en') ? enUSMessages : zhCNMessages;
}
