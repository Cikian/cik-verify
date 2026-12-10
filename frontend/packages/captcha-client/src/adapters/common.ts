import { CaptchaClientError, CaptchaErrorCode, httpStatusForCode } from '../errors.js';
import type { AdapterBaseOptions, ApiResponse, BaseCaptchaClient } from '../types.js';

export const DEFAULT_CHALLENGE_PATH = '/api/captcha/challenge';
export const DEFAULT_VERIFY_PATH = '/api/captcha/verify';
/** 服务接口文档-v1.md §1：请求体上限 256 KB。 */
export const DEFAULT_MAX_BODY_BYTES = 256 * 1024;
const MAX_TYPE_LENGTH = 64;
const CHALLENGE_ID_PATTERN = /^[a-z0-9_-]{1,128}$/;

/** 请求上下文（由各适配器从框架请求中提取，不信任请求体）。 */
export interface AdapterRequestContext {
  ip?: string;
  userAgent?: string;
}

export interface ErrorPayload {
  httpStatus: number;
  headers: Record<string, string>;
  body: ApiResponse<null>;
}

export interface ResolvedPaths {
  challengePath: string;
  verifyPath: string;
}

/** 读取并校验公共适配器配置，补全默认值。 */
export function resolveAdapterPaths(options: AdapterBaseOptions): ResolvedPaths {
  return {
    challengePath: options.challengePath ?? DEFAULT_CHALLENGE_PATH,
    verifyPath: options.verifyPath ?? DEFAULT_VERIFY_PATH,
  };
}

export function requireClient(options: AdapterBaseOptions): BaseCaptchaClient {
  if (!options?.client || typeof options.client.challenge !== 'function') {
    throw new TypeError('[captcha-client] 适配器必须传入 client');
  }
  return options.client;
}

/**
 * 处理 challenge 请求：请求体只允许 `type`（以及服务端派生、不来自 body 的 clientIp）。
 * 成功时原样返回服务端 ApiResponse。
 */
export async function handleChallenge(
  client: BaseCaptchaClient,
  rawBody: unknown,
  context: AdapterRequestContext = {},
): Promise<ApiResponse<unknown>> {
  const { type } = parseChallengeBody(rawBody);
  const callOptions = context.ip ? { clientIp: context.ip } : undefined;
  return client.challenge(type, callOptions);
}

/**
 * 处理 verify 请求：只转发 `{id, data}`；服务端 200 后签发 ticket。
 * 返回 `{code:200,msg:"OK",data:{ticket}}`；失败抛错由适配器统一映射。
 */
export async function handleVerify(
  client: BaseCaptchaClient,
  rawBody: unknown,
  context: AdapterRequestContext = {},
): Promise<ApiResponse<{ ticket: string }>> {
  const { id, data } = parseVerifyBody(rawBody);
  await client.verify(id, data);
  const ticket = await client.issueTicket({ ip: context.ip, userAgent: context.userAgent });
  return { code: CaptchaErrorCode.OK, msg: 'OK', data: { ticket } };
}

/** 将任意错误映射为响应体 + HTTP 状态；不透传 body/secret/track。 */
export function toErrorPayload(error: unknown, onError?: (error: unknown) => void): ErrorPayload {
  if (error instanceof CaptchaClientError) {
    const httpStatus = error.httpStatus > 0 ? error.httpStatus : httpStatusForCode(error.code);
    return {
      httpStatus,
      headers: error.retryAfterSeconds === undefined ? {} : { 'retry-after': String(error.retryAfterSeconds) },
      body: { code: error.code, msg: error.message, data: null },
    };
  }
  // 未预期异常：交给调用方观测，但只返回通用 5000（fail-closed，不泄露堆栈）。
  try {
    onError?.(error);
  } catch {
    // onError 自身失败不能影响响应。
  }
  return {
    httpStatus: 500,
    headers: {},
    body: { code: CaptchaErrorCode.INTERNAL, msg: '验证码服务异常', data: null },
  };
}

/** 本地参数校验错误：业务码 403，适配器映射为 HTTP 400。 */
export function badRequest(message: string): CaptchaClientError {
  return new CaptchaClientError(message, { code: CaptchaErrorCode.BAD_REQUEST, httpStatus: 0 });
}

export function parseChallengeBody(rawBody: unknown): { type?: string } {
  const record = ensureJsonObject(rawBody);
  if (record.type === undefined || record.type === null) {
    return {};
  }
  if (typeof record.type !== 'string' || record.type.length === 0 || record.type.length > MAX_TYPE_LENGTH) {
    throw badRequest('type 参数非法');
  }
  // 只允许 type；其余字段一律忽略，避免任意字段透传到 captcha 服务。
  return { type: record.type };
}

export function parseVerifyBody(rawBody: unknown): { id: string; data: Record<string, unknown> } {
  const record = ensureJsonObject(rawBody);
  const id = record.id;
  const data = record.data;
  if (typeof id !== 'string' || !CHALLENGE_ID_PATTERN.test(id)) {
    throw badRequest('id 参数非法');
  }
  if (data === null || typeof data !== 'object' || Array.isArray(data)) {
    throw badRequest('data 参数非法');
  }
  // 只转发 id/data，避免任意字段透传。
  return { id, data: data as Record<string, unknown> };
}

/** 把 string / Buffer / object 形式的请求体解析成 JSON 对象。 */
export function coerceJsonBody(rawBody: unknown): unknown {
  if (rawBody === undefined || rawBody === null) {
    throw badRequest('请求体不能为空');
  }
  if (typeof rawBody === 'string') {
    if (rawBody.trim().length === 0) {
      throw badRequest('请求体不能为空');
    }
    try {
      return JSON.parse(rawBody);
    } catch {
      throw badRequest('请求体必须是合法 JSON');
    }
  }
  if (Buffer.isBuffer(rawBody)) {
    return coerceJsonBody(rawBody.toString('utf8'));
  }
  if (rawBody instanceof Uint8Array) {
    return coerceJsonBody(Buffer.from(rawBody).toString('utf8'));
  }
  return rawBody;
}

export function ensureJsonObject(rawBody: unknown): Record<string, unknown> {
  const body = coerceJsonBody(rawBody);
  if (typeof body !== 'object' || body === null || Array.isArray(body)) {
    throw badRequest('请求体必须是 JSON 对象');
  }
  return body as Record<string, unknown>;
}

export interface NodeReadableLike {
  on(event: string, listener: (...args: never[]) => void): unknown;
  resume?(): unknown;
}

/**
 * 读取 Node 可读流请求体，超过 `maxBytes` 立即失败（HTTP 400 / code 403）。
 * 使用方：`createNodeHandler` 与 h3 无 h3 模块时的兜底。
 */
export function readNodeRequestBody(
  req: NodeReadableLike,
  maxBytes: number = DEFAULT_MAX_BODY_BYTES,
): Promise<Buffer> {
  return new Promise<Buffer>((resolve, reject) => {
    const chunks: Buffer[] = [];
    let size = 0;
    let settled = false;

    const finish = (callback: () => void): void => {
      if (settled) {
        return;
      }
      settled = true;
      callback();
    };

    req.on('data', (chunk: Uint8Array) => {
      if (settled) {
        return;
      }
      size += chunk.byteLength;
      if (size > maxBytes) {
        finish(() => {
          req.resume?.();
          reject(badRequest(`请求体超过 ${Math.floor(maxBytes / 1024)} KB 限制`));
        });
        return;
      }
      chunks.push(Buffer.from(chunk.buffer, chunk.byteOffset, chunk.byteLength));
    });
    req.on('end', () => {
      finish(() => resolve(Buffer.concat(chunks)));
    });
    req.on('error', (error: Error) => {
      finish(() => reject(error));
    });
  });
}

/** 取 URL 的 pathname（去掉 query/hash）。 */
export function getPathname(url: string | undefined): string {
  if (!url) {
    return '/';
  }
  let path = url;
  const hashIndex = path.indexOf('#');
  if (hashIndex !== -1) {
    path = path.slice(0, hashIndex);
  }
  const queryIndex = path.indexOf('?');
  if (queryIndex !== -1) {
    path = path.slice(0, queryIndex);
  }
  return path.length === 0 ? '/' : path;
}

/** 规范路径：去掉末尾 `/`（根路径除外），用于路由匹配。 */
export function normalizePath(pathname: string): string {
  if (!pathname) {
    return '/';
  }
  const withLeading = pathname.startsWith('/') ? pathname : `/${pathname}`;
  if (withLeading.length > 1 && withLeading.endsWith('/')) {
    return withLeading.replace(/\/+$/, '') || '/';
  }
  return withLeading;
}

export function matchesPath(pathname: string, configuredPath: string): boolean {
  return normalizePath(pathname) === normalizePath(configuredPath);
}

/** 从请求头对象取 header（大小写不敏感）。 */
export function getHeader(
  headers: Record<string, string | string[] | undefined> | undefined,
  name: string,
): string | undefined {
  if (!headers) {
    return undefined;
  }
  const lower = name.toLowerCase();
  for (const key of Object.keys(headers)) {
    if (key.toLowerCase() === lower) {
      const value = headers[key];
      if (Array.isArray(value)) {
        return value[0];
      }
      return value;
    }
  }
  return undefined;
}

/** 写入 JSON 响应（不依赖框架 helper）。 */
export interface NodeResponseLike {
  statusCode: number;
  setHeader(name: string, value: string | number): unknown;
  end(chunk?: string): unknown;
  status?(code: number): NodeResponseLike;
  json?(body: unknown): unknown;
  [key: string]: unknown;
}

export function writeJsonResponse(
  res: NodeResponseLike,
  status: number,
  payload: unknown,
  headers: Record<string, string> = {},
): void {
  const statusFn = res.status;
  const jsonFn = res.json;
  if (typeof statusFn === 'function' && typeof jsonFn === 'function') {
    // Express / Connect 风格
    for (const [name, value] of Object.entries(headers)) {
      res.setHeader(name, value);
    }
    statusFn.call(res, status);
    jsonFn.call(res, payload);
    return;
  }
  res.statusCode = status;
  res.setHeader('content-type', 'application/json; charset=utf-8');
  res.setHeader('cache-control', 'no-store');
  for (const [name, value] of Object.entries(headers)) {
    res.setHeader(name, value);
  }
  res.end(JSON.stringify(payload));
}
