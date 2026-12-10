/**
 * 门户 HTTP 客户端。
 *
 * - Cookie 会话（`ck_portal_session`，HttpOnly）：只依赖浏览器同源 Cookie，前端不读写令牌；
 * - 统一解析 `{ code, msg, data }`，业务码非 200 视为失败；
 * - HTTP 401 / code 4012 立即触发全局失效处理（回到登录页）；
 * - `silentUnauthorized`：探测登录态（/auth/me）时使用，避免公开页反复弹“会话失效”；
 * - 非 GET 请求由浏览器自动携带 Origin，服务端做同源校验，前端不得伪造。
 */
import { PortalApiError, PortalErrorCode, type PortalApiErrorInit } from './errors'
import type { ApiEnvelope } from './types'

let unauthorizedHandler: (() => void) | null = null

/** 注册会话失效处理器（由 main.ts 绑定到路由 + toast） */
export function setUnauthorizedHandler(handler: () => void): void {
  unauthorizedHandler = handler
}

/** 是否启用离线 mock（仅本地演示；生产必须为 false） */
export function isMockEnabled(): boolean {
  return import.meta.env.VITE_USE_MOCK === 'true'
}

/** 门户 API 基址，默认 /portal/v1，可通过 VITE_PORTAL_API_BASE 覆盖 */
export function getApiBase(): string {
  const raw = (import.meta.env.VITE_PORTAL_API_BASE || '/portal/v1').trim()
  if (!raw) return '/portal/v1'
  const withLeadingSlash = raw.startsWith('/') ? raw : `/${raw}`
  return withLeadingSlash.replace(/\/+$/, '')
}

export type HttpMethod = 'GET' | 'POST' | 'PUT' | 'DELETE'

export interface RequestOptions {
  method: HttpMethod
  /** 以 / 开头、相对 API 基址的路径（含 query） */
  path: string
  body?: unknown
  signal?: AbortSignal
  /** 401 时不触发全局回登录（用于登录态探测） */
  silentUnauthorized?: boolean
}

function asRecord(value: unknown): Record<string, unknown> | null {
  return typeof value === 'object' && value !== null ? (value as Record<string, unknown>) : null
}

function parseJson(raw: string): unknown {
  if (!raw) return null
  try {
    return JSON.parse(raw)
  } catch {
    return null
  }
}

interface ErrorInfo {
  envelope: Record<string, unknown> | null
  bodyCode?: number
  bodyMsg?: string
  retryAfterSeconds?: number
  data?: unknown
}

function mapHttpStatusToCode(status: number): number {
  switch (status) {
    case 401:
      return PortalErrorCode.UNAUTHORIZED
    case 403:
      return PortalErrorCode.FORBIDDEN
    case 404:
      return PortalErrorCode.NOT_FOUND
    case 429:
      return PortalErrorCode.RATE_LIMITED
    case 500:
      return PortalErrorCode.INTERNAL
    default:
      return status
  }
}

async function execute(options: RequestOptions): Promise<Response> {
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'Cache-Control': 'no-store',
  }
  const init: RequestInit = {
    method: options.method,
    headers,
    cache: 'no-store',
    credentials: 'same-origin',
    redirect: 'follow',
    signal: options.signal,
  }
  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json'
    init.body = JSON.stringify(options.body)
  }

  try {
    return await fetch(`${getApiBase()}${options.path}`, init)
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') throw error
    throw new PortalApiError({
      code: PortalErrorCode.NETWORK,
      serverMessage: '网络请求失败',
      cause: error,
    })
  }
}

async function readErrorInfo(response: Response): Promise<ErrorInfo> {
  const rawText = await response.text().catch(() => '')
  const envelope = asRecord(parseJson(rawText))
  const retryAfterRaw = response.headers.get('Retry-After')
  return {
    envelope,
    bodyCode: typeof envelope?.code === 'number' ? envelope.code : undefined,
    bodyMsg: typeof envelope?.msg === 'string' ? envelope.msg : undefined,
    retryAfterSeconds:
      retryAfterRaw && Number.isFinite(Number(retryAfterRaw)) ? Number(retryAfterRaw) : undefined,
    data: envelope?.data,
  }
}

function toPortalError(response: Response, info: ErrorInfo): PortalApiError {
  if (info.bodyCode !== undefined && info.bodyCode !== PortalErrorCode.OK) {
    return new PortalApiError({
      code: info.bodyCode,
      httpStatus: response.status,
      serverMessage: info.bodyMsg,
      retryAfterSeconds: info.retryAfterSeconds,
      data: info.data,
    })
  }
  const init: PortalApiErrorInit = {
    code: mapHttpStatusToCode(response.status),
    httpStatus: response.status,
    serverMessage: info.bodyMsg,
    retryAfterSeconds: info.retryAfterSeconds,
    data: info.data,
  }
  return new PortalApiError(init)
}

/** JSON 请求（GET / POST / PUT / DELETE），返回 envelope.data */
export async function request<T>(options: RequestOptions): Promise<T> {
  const response = await execute(options)
  const info = await readErrorInfo(response)

  const unauthorized = response.status === 401 || info.bodyCode === PortalErrorCode.UNAUTHORIZED
  if (unauthorized) {
    if (!options.silentUnauthorized) unauthorizedHandler?.()
    throw new PortalApiError({
      code: PortalErrorCode.UNAUTHORIZED,
      httpStatus: response.status || 401,
      serverMessage: info.bodyMsg,
    })
  }

  if (!response.ok) throw toPortalError(response, info)
  if (!info.envelope) {
    throw new PortalApiError({
      code: PortalErrorCode.INTERNAL,
      httpStatus: response.status,
      serverMessage: '响应不是合法的 JSON',
    })
  }
  if (info.bodyCode !== undefined && info.bodyCode !== PortalErrorCode.OK) {
    throw toPortalError(response, info)
  }
  return (info.envelope as unknown as ApiEnvelope<T>).data
}
