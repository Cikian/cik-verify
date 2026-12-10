import { describe, expect, it } from 'vitest';
import {
  CaptchaClientError,
  CaptchaErrorCode,
  fallbackCodeForHttpStatus,
  httpStatusForCode,
  sanitizeErrorMessage,
} from '../src/errors.js';

describe('错误码 ↔ HTTP 映射（服务接口文档-v1.md §4）', () => {
  it.each([
    [CaptchaErrorCode.OK, 200],
    [CaptchaErrorCode.CHALLENGE_INVALID, 200],
    [CaptchaErrorCode.TRACK_INVALID, 200],
    [CaptchaErrorCode.BAD_REQUEST, 400],
    [CaptchaErrorCode.UNAUTHORIZED, 401],
    [CaptchaErrorCode.FORBIDDEN, 403],
    [CaptchaErrorCode.RATE_LIMITED, 429],
    [CaptchaErrorCode.INTERNAL, 500],
    [12345, 500],
  ])('code %i → HTTP %i', (code, status) => {
    expect(httpStatusForCode(code)).toBe(status);
  });

  it.each([
    [400, CaptchaErrorCode.BAD_REQUEST],
    [401, CaptchaErrorCode.UNAUTHORIZED],
    [403, CaptchaErrorCode.FORBIDDEN],
    [404, CaptchaErrorCode.INTERNAL],
    [429, CaptchaErrorCode.RATE_LIMITED],
    [500, CaptchaErrorCode.INTERNAL],
    [502, CaptchaErrorCode.INTERNAL],
    [418, CaptchaErrorCode.INTERNAL],
  ])('HTTP %i 兜底 code %i', (status, code) => {
    expect(fallbackCodeForHttpStatus(status)).toBe(code);
  });
});

describe('CaptchaClientError', () => {
  it('包含 code/httpStatus/message 且可安全序列化', () => {
    const error = new CaptchaClientError('签名校验失败', {
      code: CaptchaErrorCode.UNAUTHORIZED,
      httpStatus: 401,
      retryAfterSeconds: 12,
    });
    expect(error).toBeInstanceOf(Error);
    expect(error.name).toBe('CaptchaClientError');
    expect(error.code).toBe(4010);
    expect(error.httpStatus).toBe(401);
    expect(error.message).toBe('签名校验失败');
    expect(error.toJSON()).toEqual({
      name: 'CaptchaClientError',
      code: 4010,
      httpStatus: 401,
      message: '签名校验失败',
      retryAfterSeconds: 12,
    });
  });

  it('retryAfterSeconds 取整且非负', () => {
    expect(new CaptchaClientError('x', { code: 4290, retryAfterSeconds: 3.9 }).retryAfterSeconds).toBe(3);
    expect(new CaptchaClientError('x', { code: 4290, retryAfterSeconds: -1 }).retryAfterSeconds).toBe(0);
    expect(new CaptchaClientError('x', { code: 4290 }).retryAfterSeconds).toBeUndefined();
  });

  it('isRetryableChallenge 仅对 4000/4001 为 true', () => {
    expect(new CaptchaClientError('x', { code: 4000 }).isRetryableChallenge).toBe(true);
    expect(new CaptchaClientError('x', { code: 4001 }).isRetryableChallenge).toBe(true);
    expect(new CaptchaClientError('x', { code: 403 }).isRetryableChallenge).toBe(false);
  });

  it('message 单行化并限长，避免日志注入', () => {
    const error = new CaptchaClientError('line1\nline2\ttab', { code: 5000 });
    expect(error.message).toBe('line1 line2 tab');
    const long = new CaptchaClientError('a'.repeat(1000), { code: 5000 });
    expect(long.message.length).toBeLessThanOrEqual(301);
  });

  it('sanitizeErrorMessage 不会保留换行', () => {
    expect(sanitizeErrorMessage('a\r\nb')).toBe('a b');
  });
});
