/**
 * captcha 业务码与 HTTP 状态映射，严格对齐 docs/接口文档/服务接口文档-v1.md §4。
 */

export const CaptchaErrorCode = {
  OK: 200,
  /** challenge 已失效 / 类型不支持。 */
  CHALLENGE_INVALID: 4000,
  /** 轨迹校验失败。 */
  TRACK_INVALID: 4001,
  /** 参数非法（含 body 过大）。 */
  BAD_REQUEST: 403,
  /** 签名 / 时间戳 / nonce 非法。 */
  UNAUTHORIZED: 4010,
  /** app 禁用 / IP 不允许。 */
  FORBIDDEN: 4030,
  /** 配额超限。 */
  RATE_LIMITED: 4290,
  /** 内部错误 / 服务不可用（fail-closed）。 */
  INTERNAL: 5000,
} as const;

export type CaptchaErrorCodeValue = (typeof CaptchaErrorCode)[keyof typeof CaptchaErrorCode];

/** 业务码 → 应返回给浏览器的 HTTP 状态。 */
export function httpStatusForCode(code: number): number {
  switch (code) {
    case CaptchaErrorCode.OK:
      return 200;
    case CaptchaErrorCode.CHALLENGE_INVALID:
    case CaptchaErrorCode.TRACK_INVALID:
      // 业务失败仍以 HTTP 200 返回，由前端根据 code 处理。
      return 200;
    case CaptchaErrorCode.BAD_REQUEST:
      return 400;
    case CaptchaErrorCode.UNAUTHORIZED:
      return 401;
    case CaptchaErrorCode.FORBIDDEN:
      return 403;
    case CaptchaErrorCode.RATE_LIMITED:
      return 429;
    case CaptchaErrorCode.INTERNAL:
      return 500;
    default:
      return 500;
  }
}

/** HTTP 状态 → 兜底业务码（响应体不可用/不含 code 时使用）。 */
export function fallbackCodeForHttpStatus(httpStatus: number): number {
  switch (httpStatus) {
    case 400:
      return CaptchaErrorCode.BAD_REQUEST;
    case 401:
      return CaptchaErrorCode.UNAUTHORIZED;
    case 403:
      return CaptchaErrorCode.FORBIDDEN;
    case 404:
      // 服务端不返回 404，出现时视为服务不可用，fail-closed。
      return CaptchaErrorCode.INTERNAL;
    case 429:
      return CaptchaErrorCode.RATE_LIMITED;
    case 500:
    case 502:
    case 503:
    case 504:
      return CaptchaErrorCode.INTERNAL;
    default:
      return CaptchaErrorCode.INTERNAL;
  }
}

export interface CaptchaClientErrorInit {
  /** 业务码，见 {@link CaptchaErrorCode}。 */
  code: number;
  /** 实际 HTTP 状态；无 HTTP 响应（网络错误/超时）时为 0。 */
  httpStatus?: number;
  /** 429 时服务端返回的 `Retry-After`（秒）。 */
  retryAfterSeconds?: number;
  /** 底层错误（不会序列化，避免泄露敏感信息）。 */
  cause?: unknown;
}

const MAX_MESSAGE_LENGTH = 300;

/**
 * 统一错误类型。
 *
 * 约束：
 * - 只包含业务码 / HTTP 状态 / 可安全展示的 message；
 * - **绝不**包含 appSecret、canonical、完整 body、track；
 * - `toJSON()` 可直接用于日志（已脱敏）。
 */
export class CaptchaClientError extends Error {
  override readonly name = 'CaptchaClientError';
  /** 业务码（服务接口文档-v1.md §4）。 */
  readonly code: number;
  /** 实际 HTTP 状态；网络错误/超时为 0。 */
  readonly httpStatus: number;
  /** 429 时的建议重试秒数。 */
  readonly retryAfterSeconds?: number;

  constructor(message: string, init: CaptchaClientErrorInit) {
    super(sanitizeErrorMessage(message));
    this.code = init.code;
    this.httpStatus = init.httpStatus ?? 0;
    if (typeof init.retryAfterSeconds === 'number' && Number.isFinite(init.retryAfterSeconds)) {
      this.retryAfterSeconds = Math.max(0, Math.floor(init.retryAfterSeconds));
    }
    if (init.cause !== undefined) {
      // 保留 cause 便于本地排查；不参与序列化/log。
      (this as { cause?: unknown }).cause = init.cause;
    }
  }

  /** 是否属于可重新发起 challenge 的业务失败（4000/4001）。 */
  get isRetryableChallenge(): boolean {
    return this.code === CaptchaErrorCode.CHALLENGE_INVALID || this.code === CaptchaErrorCode.TRACK_INVALID;
  }

  /** 安全序列化，可直接打印日志。 */
  toJSON(): {
    name: string;
    code: number;
    httpStatus: number;
    message: string;
    retryAfterSeconds?: number;
  } {
    return {
      name: this.name,
      code: this.code,
      httpStatus: this.httpStatus,
      message: this.message,
      ...(this.retryAfterSeconds === undefined ? {} : { retryAfterSeconds: this.retryAfterSeconds }),
    };
  }
}

export function isCaptchaClientError(error: unknown): error is CaptchaClientError {
  return error instanceof CaptchaClientError;
}

/** 清晰、单行、限长的错误信息；避免把响应体整段带出。 */
export function sanitizeErrorMessage(message: string): string {
  const singleLine = String(message ?? '').replace(/[\r\n\t]+/g, ' ').trim();
  if (singleLine.length <= MAX_MESSAGE_LENGTH) {
    return singleLine;
  }
  return `${singleLine.slice(0, MAX_MESSAGE_LENGTH)}…`;
}

