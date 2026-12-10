import type { AdapterBaseOptions } from '../types.js';
import {
  getHeader,
  handleChallenge,
  handleVerify,
  requireClient,
  resolveAdapterPaths,
  toErrorPayload,
  writeJsonResponse,
  type AdapterRequestContext,
  type ResolvedPaths,
} from './common.js';

/** 结构化的 Express / Connect 请求（不硬依赖 express 类型）。 */
export interface ExpressRequestLike {
  method?: string;
  url?: string;
  path?: string;
  originalUrl?: string;
  headers?: Record<string, string | string[] | undefined>;
  body?: unknown;
  ip?: string;
  socket?: { remoteAddress?: string };
  [key: string]: unknown;
}

export interface ExpressResponseLike {
  statusCode: number;
  setHeader(name: string, value: string | number): unknown;
  end(chunk?: string): unknown;
  status?(code: number): ExpressResponseLike;
  json?(body: unknown): unknown;
  headersSent?: boolean;
  [key: string]: unknown;
}

export type ExpressNextFunction = (error?: unknown) => void;
export type ExpressMiddleware = (
  req: ExpressRequestLike,
  res: ExpressResponseLike,
  next?: ExpressNextFunction,
) => void | Promise<void>;

export interface ExpressAdapterOptions extends AdapterBaseOptions {}

export interface ExpressRouter {
  challenge: ExpressMiddleware;
  verify: ExpressMiddleware;
  paths: ResolvedPaths;
}

/**
 * 创建 Express / Connect 风格中间件。
 *
 * 使用方需自行挂载路由，并建议在全局启用 JSON body parser：
 * ```ts
 * app.use(express.json({ limit: '256kb' }));
 * app.post('/api/captcha/challenge', router.challenge);
 * app.post('/api/captcha/verify', router.verify);
 * ```
 *
 * 注意：
 * - 仅支持 POST（其他方法返回 405）；
 * - challenge 只读取 body.type；verify 只转发 {id, data}；
 * - 不记录 secret/body/track；
 * - 限流由项目侧负责（本适配器不内置限流）。
 */
export function createExpressRouter(options: ExpressAdapterOptions): ExpressRouter {
  const client = requireClient(options);
  const paths = resolveAdapterPaths(options);

  const run =
    (kind: 'challenge' | 'verify'): ExpressMiddleware =>
    async (req, res, next) => {
      try {
        if ((req.method ?? 'POST').toUpperCase() !== 'POST') {
          sendError(res, {
            httpStatus: 405,
            headers: { allow: 'POST' },
            body: { code: 403, msg: '仅支持 POST', data: null },
          });
          return;
        }
        const context = extractContext(req, options);
        const payload =
          kind === 'challenge'
            ? await handleChallenge(client, req.body, context)
            : await handleVerify(client, req.body, context);
        writeJsonResponse(res, 200, payload, { 'cache-control': 'no-store' });
      } catch (error) {
        const payload = toErrorPayload(error, options.onError);
        sendError(res, payload);
      }
    };

  return {
    challenge: run('challenge'),
    verify: run('verify'),
    paths,
  };
}

function sendError(res: ExpressResponseLike, payload: ReturnType<typeof toErrorPayload>): void {
  writeJsonResponse(res, payload.httpStatus, payload.body, {
    'cache-control': 'no-store',
    ...payload.headers,
  });
}

function extractContext(
  req: ExpressRequestLike,
  options: AdapterBaseOptions,
): AdapterRequestContext {
  const ip =
    options.getClientIp?.(req) ??
    (typeof req.ip === 'string' && req.ip.length > 0 ? req.ip : req.socket?.remoteAddress);
  const userAgent =
    options.getUserAgent?.(req) ?? getHeader(req.headers, 'user-agent') ?? undefined;
  return { ip, userAgent };
}

// 保持类型导出可用（部分项目直接引用该函数）。
export type { ExpressAdapterOptions as ExpressOptions };
