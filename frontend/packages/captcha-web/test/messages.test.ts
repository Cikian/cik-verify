import { describe, expect, it } from 'vitest';
import {
  enUSMessages,
  getBuiltinMessages,
  normalizeLocale,
  resolveMessages,
  toTacI18n,
  zhCNMessages,
} from '../src/messages.js';

describe('captcha-web i18n 文案', () => {
  it('未配置翻译时默认中文（locale 不影响文案）', () => {
    expect(resolveMessages(undefined).sliderTitle).toBe('拖动滑块完成拼图');
    expect(resolveMessages('zh').sliderTitle).toBe('拖动滑块完成拼图');
    expect(resolveMessages('en').sliderTitle).toBe('拖动滑块完成拼图');
    expect(resolveMessages('en-US').overlayLabel).toBe('安全验证');
  });

  it('需要英文时显式使用内置英文文案', () => {
    expect(getBuiltinMessages('en-US').sliderTitle).toBe(enUSMessages.sliderTitle);
    expect(resolveMessages('en-US', enUSMessages).overlayLabel).toBe('Security verification');
  });

  it('messages 覆盖只替换指定字段，缺失字段回退中文', () => {
    const messages = resolveMessages('en-US', { sliderTitle: 'Slide to fit' });
    expect(messages.sliderTitle).toBe('Slide to fit');
    expect(messages.tipsError).toBe(zhCNMessages.tipsError);
  });

  it('映射到 tac 的 i18n 键', () => {
    const i18n = toTacI18n(resolveMessages('en-US', enUSMessages));
    expect(i18n.tips_success).toBe(enUSMessages.tipsSuccess);
    expect(i18n.tips_network_error).toBe(enUSMessages.tipsNetworkError);
    expect(i18n.image_click_confirm).toBe('Confirm');
    expect(i18n.close_title).toBe('Close verification');
  });

  it('空 locale 回退 zh-CN', () => {
    expect(normalizeLocale('')).toBe('zh-CN');
    expect(normalizeLocale('  ')).toBe('zh-CN');
    expect(normalizeLocale('fr-FR')).toBe('fr-FR');
  });

  it('内置字典包含所有文案字段', () => {
    for (const messages of [zhCNMessages, enUSMessages]) {
      expect(Object.keys(messages).sort()).toEqual(Object.keys(zhCNMessages).sort());
    }
  });
});
