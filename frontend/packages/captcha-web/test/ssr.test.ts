// @vitest-environment node
import { describe, expect, it } from 'vitest';
import { createCaptcha, isSupported } from '../src/index.js';

describe('SSR 安全（Node 环境无 window/document）', () => {
  it('模块可在 Node 中导入，isSupported() === false', () => {
    expect(typeof window).toBe('undefined');
    expect(isSupported()).toBe(false);
  });

  it('createCaptcha() 可安全构造，open() 明确 reject unsupported', async () => {
    const captcha = createCaptcha({ challengeUrl: '/api/captcha/challenge' });
    expect(captcha.isOpen).toBe(false);
    await expect(captcha.open()).rejects.toMatchObject({
      reason: 'unsupported',
      message: expect.stringContaining('ClientOnly'),
    });
    // destroy 在 SSR 下也是 no-op
    captcha.destroy();
    expect(captcha.isOpen).toBe(false);
  });
});
