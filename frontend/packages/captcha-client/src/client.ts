import {
  buildCanonical,
  createNonce,
  createTicketValue,
  hashUserAgent,
  hmacSha256Hex,
} from './canonical.js';
import {
  CaptchaClientError,
  CaptchaErrorCode,
  fallbackCodeForHttpStatus,
  sanitizeErrorMessage,
} from './errors.js';
import { MemoryTicketStore } from './ticket/memory.js';
import type {
  ApiResponse,
  BaseCaptchaClient,
  CaptchaClientOptions,
  CaptchaType,
  ChallengeCallOptions,
  ChallengeData,
  TicketContext,
  TicketRecord,
  TicketStore,
} from './types.js';

export const DEFAULT_TIMEOUT_MILLIS = 3000;
export const DEFAULT_TICKET_TTL_SECONDS = 120;
export const DEFAULT_TICKET_KEY_PREFIX = 'captcha:ticket';
export const SERVICE_ENDPOINTS = {
  challenge: '/v1/challenge',
  verify: '/v1/verify',
} as const;

/** 32 字节 base64url（43 字符）。 */
export const TICKET_PATTERN = /^[A-Za-z0-9_-]{43}$/;
/** nonce：32 字符无横线 UUID（满足服务端 `^[A-Za-z0-9_-]{8,64}$`）。 */
export const NONCE_PATTERN = /^[A-Za-z0-9_-]{8,64}$/;
/** 应用 ID 规则（服务接口文档-v1.md §2）。 */
export const APP_ID_PATTERN = /^[a-z0-9][a-z0-9_-]{2,31}$/;
/** challenge id 允许的字符（服务端校验 `^[a-z0-9_-]+$`，长度上限 128）。 */
const CHALLENGE_ID_PATTERN = /^[a-z0-9_-]{1,128}$/;

const MAX_TYPE_LENGTH = 64;

interface ResolvedTarget {
  url: string;
  pathWithQuery: string;
}

/**
 * CikVerify Node SDK 核心客户端。
 *
 * - HMAC 签名严格按 docs/接口文档/服务接口文档-v1.md §2.1；
 * - 超时 3s（AbortController），**不重试**；
 * - 非 2xx / 业务码非 200 → 抛 {@link CaptchaClientError}（fail-closed）；
 * - 票据签发/消费见 {@link issueTicket} / {@link consumeTicket}。
 *
 * 日志安全：本类不会主动打印 secret/canonical/body/track；错误对象已脱敏。
 */
export class CaptchaClient implements BaseCaptchaClient {
  readonly serviceUrl: string;
  readonly appId: string;
  readonly timeoutMillis: number;
  readonly ticketTtlSeconds: number;
  readonly ticketBindUa: boolean;
  readonly ticketStore: TicketStore;

  private readonly appSecret: string;
  private readonly ticketKeyPrefix: string;
  private readonly fetchImpl: typeof fetch;
  private readonly now: () => number;
  private readonly nonceFactory: () => string;

  constructor(options: CaptchaClientOptions) {
    const serviceUrl = requireNonEmptyString(options?.serviceUrl, 'serviceUrl');
    const appId = requireNonEmptyString(options?.appId, 'appId');
    const appSecret = options?.appSecret;
    if (typeof appSecret !== 'string' || appSecret.length < 32) {
      // 与 Java SDK 对齐：启动即失败（fail-fast），且错误信息不包含 secret。
      throw new TypeError('[captcha-client] appSecret 至少需要 32 个字符（请通过环境变量注入）');
    }
    if (!APP_ID_PATTERN.test(appId)) {
      throw new TypeError('[captcha-client] appId 不合法，需匹配 ^[a-z0-9][a-z0-9_-]{2,31}$');
    }

    const parsed = parseServiceUrl(serviceUrl);
    if (!parsed) {
      throw new TypeError('[captcha-client] serviceUrl 必须是合法的 http(s) URL');
    }
    if (parsed.protocol !== 'https:' && !isLoopbackHost(parsed.hostname)) {
      throw new TypeError(
        '[captcha-client] 生产环境 serviceUrl 必须使用 https（仅 localhost/127.0.0.1/::1 允许 http 本地开发）',
      );
    }

    const timeoutMillis = options.timeoutMillis ?? DEFAULT_TIMEOUT_MILLIS;
    if (!Number.isFinite(timeoutMillis) || timeoutMillis < 0) {
      throw new TypeError('[captcha-client] timeoutMillis 必须是非负数（0 表示不限制）');
    }
    const ticketTtlSeconds = options.ticketTtlSeconds ?? DEFAULT_TICKET_TTL_SECONDS;
    if (!Number.isInteger(ticketTtlSeconds) || ticketTtlSeconds <= 0) {
      throw new TypeError('[captcha-client] ticketTtlSeconds 必须为正整数');
    }

    this.serviceUrl = serviceUrl;
    this.appId = appId;
    this.appSecret = appSecret;
    this.timeoutMillis = timeoutMillis;
    this.ticketTtlSeconds = ticketTtlSeconds;
    this.ticketBindUa = options.ticketBindUa !== false;
    this.ticketKeyPrefix = options.ticketKeyPrefix ?? DEFAULT_TICKET_KEY_PREFIX;
    if (!this.ticketKeyPrefix) {
      throw new TypeError('[captcha-client] ticketKeyPrefix 不能为空');
    }
    this.ticketStore = options.ticketStore ?? new MemoryTicketStore();
    const fetchImpl =
      options.fetch ??
      (typeof globalThis.fetch === 'function' ? globalThis.fetch.bind(globalThis) : undefined);
    if (typeof fetchImpl !== 'function') {
      throw new TypeError('[captcha-client] 当前运行时不支持 fetch，请升级到 Node ≥ 18 或注入 fetch');
    }
    this.fetchImpl = fetchImpl;
    this.now = options.now ?? Date.now;
    this.nonceFactory = options.nonceFactory ?? createNonce;
  }

  /**
   * 调用 captcha 服务 `POST /v1/challenge`。
   *
   * @param type 验证码类型；省略则使用服务端 app 配置的 defaultType。
   * @param callOptions.clientIp 客户端 IP（仅日志/风控参考，不参与配额）。
   */
  async challenge(
    type?: CaptchaType | string,
    callOptions?: ChallengeCallOptions,
  ): Promise<ApiResponse<ChallengeData>> {
    const body: Record<string, unknown> = {};
    if (type !== undefined && type !== null) {
      if (typeof type !== 'string' || type.length === 0 || type.length > MAX_TYPE_LENGTH) {
        throw new CaptchaClientError('type 参数非法', {
          code: CaptchaErrorCode.BAD_REQUEST,
          httpStatus: 0,
        });
      }
      body.type = type;
    }
    if (callOptions?.clientIp) {
      body.clientIp = callOptions.clientIp;
    }
    return this.request<ChallengeData>(SERVICE_ENDPOINTS.challenge, body);
  }

  /**
   * 调用 captcha 服务 `POST /v1/verify`。
   *
   * 成功返回服务端原始响应（`{code:200,msg:"OK",data:null}`）；
   * 业务失败（4000/4001/403…）与传输失败都会抛出 {@link CaptchaClientError}。
   */
  async verify(id: string, data: unknown): Promise<ApiResponse<null>> {
    if (typeof id !== 'string' || !CHALLENGE_ID_PATTERN.test(id)) {
      throw new CaptchaClientError('challenge id 参数非法', {
        code: CaptchaErrorCode.BAD_REQUEST,
        httpStatus: 0,
      });
    }
    if (data === null || typeof data !== 'object') {
      throw new CaptchaClientError('data 参数非法', {
        code: CaptchaErrorCode.BAD_REQUEST,
        httpStatus: 0,
      });
    }
    return this.request<null>(SERVICE_ENDPOINTS.verify, { id, data });
  }

  /**
   * 签发一次性 ticket（32 字节 base64url，43 字符），存入 ticketStore，TTL 默认 120s。
   *
   * 存储异常会抛 {@link CaptchaClientError}(5000)，调用方必须按 fail-closed 处理。
   */
  async issueTicket(context: TicketContext = {}): Promise<string> {
    const ticket = createTicketValue();
    const record: TicketRecord = {
      ip: normalizeIp(context.ip),
      uaHash: hashUserAgent(context.userAgent),
      createdAt: this.now(),
    };
    try {
      await this.ticketStore.save(this.ticketKey(ticket), record, this.ticketTtlSeconds);
    } catch (error) {
      throw new CaptchaClientError('票据存储不可用，已按 fail-closed 处理', {
        code: CaptchaErrorCode.INTERNAL,
        httpStatus: 0,
        cause: error,
      });
    }
    return ticket;
  }

  /**
   * 原子消费 ticket，并校验 IP（始终）与 UA hash（`ticketBindUa !== false` 时）。
   *
   * - 票据格式非法 / 不存在 / 已过期 / 绑定不匹配 → `false`；
   * - 票据只要被取出即删除（即使绑定校验失败也不可复用，防重放）；
   * - 存储异常会抛 {@link CaptchaClientError}(5000)，**调用方必须拒绝业务**。
   */
  async consumeTicket(ticket: string, context: TicketContext = {}): Promise<boolean> {
    if (typeof ticket !== 'string' || !TICKET_PATTERN.test(ticket)) {
      return false;
    }
    let record: TicketRecord | null;
    try {
      record = await this.ticketStore.consume(this.ticketKey(ticket));
    } catch (error) {
      throw new CaptchaClientError('票据存储不可用，已按 fail-closed 处理', {
        code: CaptchaErrorCode.INTERNAL,
        httpStatus: 0,
        cause: error,
      });
    }
    if (!record) {
      return false;
    }
    if (this.ticketBindUa && record.uaHash !== hashUserAgent(context.userAgent)) {
      return false;
    }
    if (record.ip !== normalizeIp(context.ip)) {
      return false;
    }
    return true;
  }

  /** 释放 ticketStore 持有的连接（如 Redis）。 */
  async close(): Promise<void> {
    await this.ticketStore.close?.();
  }

  /** 票据在存储中的完整 key：`{prefix}:{appId}:{ticket}`。 */
  ticketKey(ticket: string): string {
    return `${this.ticketKeyPrefix}:${this.appId}:${ticket}`;
  }

  /**
   * 发起一次签名请求（no retry）。
   * 注意：请求体只序列化一次，签名与发送使用同一份字节，避免「先反序列化再序列化」。
   */
  private async request<T>(endpoint: string, body: unknown): Promise<ApiResponse<T>> {
    const rawBody = JSON.stringify(body);
    const bodyBytes = Buffer.from(rawBody, 'utf8');
    const timestamp = String(Math.floor(this.now() / 1000));
    const nonce = this.nonceFactory();
    if (!NONCE_PATTERN.test(nonce)) {
      throw new CaptchaClientError('生成的 nonce 不合法', {
        code: CaptchaErrorCode.INTERNAL,
        httpStatus: 0,
      });
    }
    const target = resolveServiceTarget(this.serviceUrl, endpoint);
    const canonical = buildCanonical({
      method: 'POST',
      path: target.pathWithQuery,
      timestamp,
      nonce,
      rawBody: bodyBytes,
    });
    const signature = hmacSha256Hex(this.appSecret, canonical);

    const controller = new AbortController();
    let timer: ReturnType<typeof setTimeout> | undefined;
    if (this.timeoutMillis > 0) {
      timer = setTimeout(() => controller.abort(), this.timeoutMillis);
    }

    let response: Response;
    try {
      response = await this.fetchImpl(target.url, {
        method: 'POST',
        headers: {
          'content-type': 'application/json; charset=utf-8',
          accept: 'application/json',
          'x-captcha-app-id': this.appId,
          'x-captcha-timestamp': timestamp,
          'x-captcha-nonce': nonce,
          'x-captcha-signature': signature,
        },
        body: bodyBytes,
        signal: controller.signal,
      });
    } catch (error) {
      if (timer) {
        clearTimeout(timer);
      }
      if (isAbortError(error)) {
        throw new CaptchaClientError(`captcha 服务请求超时（>${this.timeoutMillis}ms）`, {
          code: CaptchaErrorCode.INTERNAL,
          httpStatus: 0,
          cause: error,
        });
      }
      throw new CaptchaClientError('captcha 服务请求失败（网络错误）', {
        code: CaptchaErrorCode.INTERNAL,
        httpStatus: 0,
        cause: error,
      });
    } finally {
      if (timer) {
        clearTimeout(timer);
      }
    }

    return this.parseResponse<T>(response);
  }

  private async parseResponse<T>(response: Response): Promise<ApiResponse<T>> {
    const httpStatus = response.status;
    const retryAfterSeconds = parseRetryAfter(response.headers.get('retry-after'));

    let text = '';
    try {
      text = await response.text();
    } catch (error) {
      throw new CaptchaClientError(`captcha 服务响应读取失败（HTTP ${httpStatus}）`, {
        code: CaptchaErrorCode.INTERNAL,
        httpStatus,
        cause: error,
      });
    }

    let parsed: unknown = null;
    if (text.length > 0) {
      try {
        parsed = JSON.parse(text);
      } catch {
        parsed = null;
      }
    }
    const body = isRecord(parsed) ? (parsed as Partial<ApiResponse<unknown>>) : null;
    const bodyCode = typeof body?.code === 'number' ? body.code : undefined;

    if (httpStatus < 200 || httpStatus >= 300) {
      throw new CaptchaClientError(buildErrorMessage(bodyCode, body, httpStatus), {
        code: bodyCode ?? fallbackCodeForHttpStatus(httpStatus),
        httpStatus,
        retryAfterSeconds,
      });
    }

    if (!body || bodyCode === undefined) {
      throw new CaptchaClientError(`captcha 服务响应格式非法（HTTP ${httpStatus}）`, {
        code: CaptchaErrorCode.INTERNAL,
        httpStatus,
      });
    }

    if (bodyCode !== CaptchaErrorCode.OK) {
      throw new CaptchaClientError(buildErrorMessage(bodyCode, body, httpStatus), {
        code: bodyCode,
        httpStatus,
        retryAfterSeconds,
      });
    }

    return body as ApiResponse<T>;
  }
}

/** 规范化客户端 IP：去空白、去掉 IPv6-mapped IPv4 前缀。 */
export function normalizeIp(ip: string | undefined | null): string {
  if (typeof ip !== 'string') {
    return '';
  }
  const trimmed = ip.trim();
  if (trimmed.toLowerCase().startsWith('::ffff:') && trimmed.includes('.')) {
    return trimmed.slice('::ffff:'.length);
  }
  return trimmed;
}

/**
 * 拼接 captcha 服务 URL。
 * - `serviceUrl` 已以 `/v1` 结尾时不再重复拼接；
 * - 返回的 path 用于 canonical（不含域名）。
 */
export function resolveServiceTarget(serviceUrl: string, endpoint: string): ResolvedTarget {
  const base = parseServiceUrl(serviceUrl);
  if (!base) {
    throw new TypeError('[captcha-client] serviceUrl 必须是合法的 http(s) URL');
  }
  const stripped = base.pathname.replace(/\/+$/, '');
  const pathname = stripped.endsWith('/v1') ? `${stripped.slice(0, -3)}${endpoint}` : `${stripped}${endpoint}`;
  return {
    url: `${base.origin}${pathname}`,
    pathWithQuery: pathname,
  };
}

function parseServiceUrl(serviceUrl: string): URL | null {
  try {
    const url = new URL(serviceUrl);
    if (url.protocol !== 'http:' && url.protocol !== 'https:') {
      return null;
    }
    return url;
  } catch {
    return null;
  }
}

/** 仅允许本地回环地址使用 http；其余必须 https。 */
function isLoopbackHost(hostname: string): boolean {
  const host = hostname.toLowerCase();
  return host === 'localhost' || host === '127.0.0.1' || host === '[::1]' || host === '::1';
}

function requireNonEmptyString(value: unknown, name: string): string {
  if (typeof value !== 'string' || value.trim().length === 0) {
    throw new TypeError(`[captcha-client] ${name} 不能为空`);
  }
  return value.trim();
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null;
}

function isAbortError(error: unknown): boolean {
  if (!(error instanceof Error)) {
    return false;
  }
  return error.name === 'AbortError' || (error as { code?: unknown }).code === 'ABORT_ERR';
}

function parseRetryAfter(header: string | null): number | undefined {
  if (!header) {
    return undefined;
  }
  const seconds = Number.parseInt(header, 10);
  if (!Number.isFinite(seconds) || seconds < 0) {
    return undefined;
  }
  return seconds;
}

/**
 * 错误信息构造：只使用服务端 `msg`（限长、单行），绝不附带 body/track/secret。
 */
function buildErrorMessage(
  code: number | undefined,
  body: Partial<ApiResponse<unknown>> | null,
  httpStatus: number,
): string {
  const serverMessage = typeof body?.msg === 'string' ? body.msg : '';
  if (serverMessage.length > 0) {
    return sanitizeErrorMessage(serverMessage);
  }
  if (code !== undefined) {
    return `captcha 服务返回业务错误 code=${code}（HTTP ${httpStatus}）`;
  }
  return `captcha 服务返回异常状态（HTTP ${httpStatus}）`;
}
