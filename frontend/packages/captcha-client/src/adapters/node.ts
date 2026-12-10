import type { AdapterBaseOptions } from '../types.js';
import {
  DEFAULT_MAX_BODY_BYTES,
  getHeader,
  getPathname,
  handleChallenge,
  handleVerify,
  matchesPath,
  readNodeRequestBody,
  requireClient,
  resolveAdapterPaths,
  toErrorPayload,
  writeJsonResponse,
  type AdapterRequestContext,
  type NodeReadableLike,
  type NodeResponseLike,
} from './common.js';

export interface NodeRequestLike extends NodeReadableLike {
  method?: string;
  url?: string;
  headers?: Record<string, string | string[] | undefined>;
  socket?: { remoteAddress?: string };
}

export interface NodeHandlerOptions extends AdapterBaseOptions {}

export type NodeHandler = (req: NodeRequestLike, res: NodeResponseLike) => Promise<void>;

/**
 * 通用 Node `(req, res)` handler，可直接用于 `http.createServer`、
 * Fastify（`fastify.all('*', (req, reply) => handler(req.raw, reply.raw))`）或
 * Koa（`ctx.req/ctx.res`）。
 *
 * - 按 `challengePath` / `verifyPath` 匹配路径（忽略 query、容忍末尾 `/`）；
 * - 仅支持 POST；
 * - 自行读取请求体并限制 256 KB；
 * - 成功/失败均为 `application/json`，失败映射见 docs/接口文档/服务接口文档-v1.md §4；
 * - 限流由项目侧负责（本 handler 不内置限流）。
 */
export function createNodeHandler(options: NodeHandlerOptions): NodeHandler {
  const client = requireClient(options);
  const paths = resolveAdapterPaths(options);
  const maxBodyBytes = options.maxBodyBytes ?? DEFAULT_MAX_BODY_BYTES;

  return async (req, res) => {
    const method = (req.method ?? 'GET').toUpperCase();
    if (method !== 'POST') {
      writeJsonResponse(
        res,
        405,
        { code: 403, msg: '仅支持 POST', data: null },
        { allow: 'POST' },
      );
      return;
    }

    const pathname = getPathname(req.url);
    const isChallenge = matchesPath(pathname, paths.challengePath);
    const isVerify = matchesPath(pathname, paths.verifyPath);
    if (!isChallenge && !isVerify) {
      writeJsonResponse(res, 404, { code: 404, msg: '接口不存在', data: null });
      return;
    }

    try {
      let rawBody: Buffer;
      try {
        rawBody = await readNodeRequestBody(req, maxBodyBytes);
      } catch (error) {
        const payload = toErrorPayload(error, options.onError);
        writeJsonResponse(res, payload.httpStatus, payload.body, payload.headers);
        return;
      }

      const context = extractContext(req, options);
      const payload = isChallenge
        ? await handleChallenge(client, rawBody, context)
        : await handleVerify(client, rawBody, context);
      writeJsonResponse(res, 200, payload, { 'cache-control': 'no-store' });
    } catch (error) {
      const payload = toErrorPayload(error, options.onError);
      writeJsonResponse(res, payload.httpStatus, payload.body, payload.headers);
    }
  };
}

function extractContext(req: NodeRequestLike, options: NodeHandlerOptions): AdapterRequestContext {
  const ip =
    options.getClientIp?.(req) ??
    (typeof req.socket?.remoteAddress === 'string' ? req.socket.remoteAddress : undefined);
  const userAgent = options.getUserAgent?.(req) ?? getHeader(req.headers, 'user-agent');
  return { ip, userAgent };
}
