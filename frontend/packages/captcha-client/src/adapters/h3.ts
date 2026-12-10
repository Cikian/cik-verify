import { badRequest } from './common.js';
import type { AdapterBaseOptions, ApiResponse } from '../types.js';
import {
  DEFAULT_MAX_BODY_BYTES,
  getHeader,
  handleChallenge,
  handleVerify,
  readNodeRequestBody,
  requireClient,
  resolveAdapterPaths,
  toErrorPayload,
  type AdapterRequestContext,
  type NodeReadableLike,
  type NodeResponseLike,
  type ResolvedPaths,
} from './common.js';

/**
 * h3 / Nitro 事件的结构化类型（不硬依赖 h3 包）。
 * 同时兼容 h3 v1（`event.node.req`）与 h3 v2 / Nitro（Web `Request` 风格）。
 */
export interface H3EventLike {
  node?: {
    req?: NodeReadableLike & {
      headers?: Record<string, string | string[] | undefined>;
      socket?: { remoteAddress?: string };
    };
    res?: NodeResponseLike;
  };
  req?: {
    json?: () => Promise<unknown>;
    headers?: { get?: (name: string) => string | null } | Record<string, string>;
  };
  _requestBody?: unknown;
  context?: Record<string, unknown>;
  [key: string]: unknown;
}

/** h3 模块的可选结构，可由调用方注入（推荐），避免硬依赖。 */
export interface H3ModuleLike {
  readBody?: (event: unknown) => Promise<unknown>;
  setResponseStatus?: (event: unknown, status: number) => void;
  getRequestIP?: (event: unknown, options?: { xForwardedFor?: boolean }) => string | undefined;
  getHeader?: (event: unknown, name: string) => string | undefined;
  setHeader?: (event: unknown, name: string, value: string) => void;
}

export interface H3HandlersOptions extends AdapterBaseOptions {
  /**
   * 注入 h3 模块（`import * as h3 from 'h3'`）。
   * 不注入时退化为直接使用 `event.node.req/res`，兼容 Nitro/h3 v1。
   */
  h3?: H3ModuleLike;
}

export type H3Handler = (event: H3EventLike) => Promise<ApiResponse<unknown>>;

export interface H3Handlers {
  challengeHandler: H3Handler;
  verifyHandler: H3Handler;
  paths: ResolvedPaths;
}

/**
 * 创建 Nitro/h3 handler 工厂：
 *
 * ```ts
 * // server/api/captcha/challenge.post.ts
 * import { createH3Handlers } from '@cikian/captcha-client';
 * const h = createH3Handlers({ client, h3 });
 * export default defineEventHandler(h.challengeHandler);
 * ```
 *
 * - challenge 只读取 body.type；verify 只转发 {id, data}；
 * - 成功返回 `{code:200,...}`；verify 成功签发 ticket；
 * - 失败按 服务接口文档-v1.md §4 映射业务码/HTTP 状态（fail-closed）；
 * - 限流由项目侧负责（本适配器不内置限流）。
 */
export function createH3Handlers(options: H3HandlersOptions): H3Handlers {
  const client = requireClient(options);
  const paths = resolveAdapterPaths(options);
  const maxBodyBytes = options.maxBodyBytes ?? DEFAULT_MAX_BODY_BYTES;

  const run =
    (kind: 'challenge' | 'verify'): H3Handler =>
    async (event) => {
      try {
        const rawBody = await readH3Body(event, options.h3, maxBodyBytes);
        const context = extractH3Context(event, options, options.h3);
        const payload =
          kind === 'challenge'
            ? await handleChallenge(client, rawBody, context)
            : await handleVerify(client, rawBody, context);
        applyStatus(event, options.h3, 200);
        applyHeader(event, options.h3, 'cache-control', 'no-store');
        return payload;
      } catch (error) {
        const payload = toErrorPayload(error, options.onError);
        applyStatus(event, options.h3, payload.httpStatus);
        applyHeader(event, options.h3, 'cache-control', 'no-store');
        for (const [name, value] of Object.entries(payload.headers)) {
          applyHeader(event, options.h3, name, value);
        }
        return payload.body;
      }
    };

  return {
    challengeHandler: run('challenge'),
    verifyHandler: run('verify'),
    paths,
  };
}

async function readH3Body(
  event: H3EventLike,
  h3: H3ModuleLike | undefined,
  maxBodyBytes: number,
): Promise<unknown> {
  if (typeof h3?.readBody === 'function') {
    return h3.readBody(event);
  }
  if (event._requestBody !== undefined) {
    return event._requestBody;
  }
  const nodeRequest = event.node?.req;
  if (nodeRequest) {
    return readNodeRequestBody(nodeRequest, maxBodyBytes);
  }
  if (typeof event.req?.json === 'function') {
    try {
      return await event.req.json();
    } catch {
      throw badRequest('请求体必须是合法 JSON');
    }
  }
  throw badRequest('无法读取请求体');
}

function extractH3Context(
  event: H3EventLike,
  options: H3HandlersOptions,
  h3: H3ModuleLike | undefined,
): AdapterRequestContext {
  let ip = options.getClientIp?.(event);
  if (!ip && typeof h3?.getRequestIP === 'function') {
    ip = h3.getRequestIP(event, { xForwardedFor: false });
  }
  if (!ip) {
    ip = event.node?.req?.socket?.remoteAddress;
  }

  let userAgent = options.getUserAgent?.(event);
  if (!userAgent && typeof h3?.getHeader === 'function') {
    userAgent = h3.getHeader(event, 'user-agent');
  }
  if (!userAgent) {
    userAgent = getHeader(event.node?.req?.headers, 'user-agent');
  }
  if (!userAgent) {
    const headers = event.req?.headers;
    if (headers && typeof (headers as { get?: unknown }).get === 'function') {
      userAgent = (headers as { get: (name: string) => string | null }).get('user-agent') ?? undefined;
    } else if (headers && typeof headers === 'object') {
      userAgent = getHeader(headers as Record<string, string | string[] | undefined>, 'user-agent');
    }
  }
  return { ip, userAgent };
}

function applyStatus(event: H3EventLike, h3: H3ModuleLike | undefined, status: number): void {
  if (typeof h3?.setResponseStatus === 'function') {
    h3.setResponseStatus(event, status);
    return;
  }
  if (event.node?.res) {
    event.node.res.statusCode = status;
  }
}

function applyHeader(
  event: H3EventLike,
  h3: H3ModuleLike | undefined,
  name: string,
  value: string,
): void {
  if (typeof h3?.setHeader === 'function') {
    h3.setHeader(event, name, value);
    return;
  }
  if (event.node?.res) {
    event.node.res.setHeader(name, value);
  }
}
