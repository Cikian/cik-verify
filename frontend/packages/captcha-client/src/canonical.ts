import { createHash, createHmac, randomBytes, randomUUID } from 'node:crypto';

/**
 * canonical request 与 HMAC 签名实现，严格对齐 docs/接口文档/服务接口文档-v1.md §2.1：
 *
 * ```
 * METHOD + "\n" +
 * PATH_WITH_SORTED_QUERY + "\n" +
 * TIMESTAMP + "\n" +
 * NONCE + "\n" +
 * lowercase_hex(SHA256(rawBodyBytes))
 * ```
 *
 * 末尾**不加**换行；签名值为 `lowercase_hex(HMAC_SHA256(appSecret, canonical))`。
 */

/** 原始请求体（字节或字符串，字符串按 UTF-8 编码）。 */
export type RawBody = Uint8Array | ArrayBuffer | string;

export interface CanonicalRequestInput {
  /** HTTP 方法，内部统一转大写。 */
  method: string;
  /** 仅路径 + 可选 query，不含 scheme/host。 */
  path: string;
  /** 秒级时间戳（字符串需与请求头完全一致）。 */
  timestamp: string | number;
  /** 一次性 nonce，字符串需与请求头完全一致。 */
  nonce: string;
  /** HTTP 请求体的原始字节。 */
  rawBody: RawBody;
}

/** 计算 body 的小写 hex SHA256。 */
export function sha256Hex(rawBody: RawBody): string {
  return createHash('sha256').update(toBuffer(rawBody)).digest('hex');
}

/** 计算小写 hex HMAC-SHA256。 */
export function hmacSha256Hex(secret: string | Uint8Array, canonical: string): string {
  return createHmac('sha256', secret).update(canonical, 'utf8').digest('hex');
}

/**
 * 生成 `PATH_WITH_SORTED_QUERY`：
 * - 无 query 时原样返回 path；
 * - 有 query 时按参数名升序排序，同名参数保持原始顺序（稳定排序）；
 * - 保留参数原始编码，避免二次编码改变签名原文。
 */
export function pathWithSortedQuery(rawPath: string): string {
  const path = typeof rawPath === 'string' && rawPath.length > 0 ? rawPath : '/';
  const queryIndex = path.indexOf('?');
  if (queryIndex === -1) {
    return path;
  }
  const pathname = path.slice(0, queryIndex) || '/';
  const query = path.slice(queryIndex + 1);
  if (query.length === 0) {
    return pathname;
  }
  const pairs = query
    .split('&')
    .filter((item) => item.length > 0)
    .map((raw, index) => {
      const eq = raw.indexOf('=');
      const key = eq === -1 ? raw : raw.slice(0, eq);
      return { raw, key, index };
    });
  // Array.prototype.sort 在 Node ≥ 18 中稳定，同名参数保持原顺序。
  pairs.sort((a, b) => (a.key < b.key ? -1 : a.key > b.key ? 1 : a.index - b.index));
  if (pairs.length === 0) {
    return pathname;
  }
  return `${pathname}?${pairs.map((pair) => pair.raw).join('&')}`;
}

/** 按契约拼接 canonical 字符串。 */
export function buildCanonical(input: CanonicalRequestInput): string {
  const method = String(input.method).toUpperCase();
  const pathWithQuery = pathWithSortedQuery(input.path);
  const timestamp = String(input.timestamp);
  const nonce = String(input.nonce);
  const bodyHash = sha256Hex(input.rawBody);
  return `${method}\n${pathWithQuery}\n${timestamp}\n${nonce}\n${bodyHash}`;
}

/** canonical → 小写 hex 签名。 */
export function signCanonical(secret: string | Uint8Array, canonical: string): string {
  return hmacSha256Hex(secret, canonical);
}

/** 生成 32 字符、无横线的 nonce（UUID v4），符合 `^[A-Za-z0-9_-]{8,64}$`。 */
export function createNonce(): string {
  return randomUUID().replace(/-/g, '');
}

/** 32 字节随机 base64url（43 字符），用于票据。 */
export function createTicketValue(): string {
  return randomBytes(32).toString('base64url');
}

/** `sha256(userAgent)` 小写 hex；UA 缺失时对空字符串哈希（签发/校验必须一致）。 */
export function hashUserAgent(userAgent: string | undefined | null): string {
  return sha256Hex(typeof userAgent === 'string' ? userAgent : '');
}

function toBuffer(rawBody: RawBody): Buffer {
  if (typeof rawBody === 'string') {
    return Buffer.from(rawBody, 'utf8');
  }
  if (rawBody instanceof Uint8Array) {
    return Buffer.from(rawBody.buffer, rawBody.byteOffset, rawBody.byteLength);
  }
  return Buffer.from(rawBody);
}
