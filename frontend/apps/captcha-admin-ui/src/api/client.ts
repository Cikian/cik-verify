/**
 * 管理面 HTTP 客户端。
 *
 * - 统一携带 `X-Admin-Session`（登录会话 token 仅来自 sessionStorage，不落 URL / 日志）；
 * - 统一解析 `{ code, msg, data }`，业务码非 200 视为失败；
 * - 401 / 4011 立即清除 token 并触发全局拦截（回登录页）；
 * - 使用 `cache: 'no-store'` 与 `credentials: 'same-origin'`，与管理端 no-store 语义一致；
 * - 支持 JSON、multipart/form-data 与二进制（资源预览）三类请求体。
 */
import { clearToken, readToken } from '@/auth/token'
import { AdminApiError, AdminErrorCode, type AdminApiErrorInit } from './errors'
import type { ApiEnvelope } from './types'

let unauthorizedHandler: (() => void) | null = null

/** 注册会话失效处理器（由 main.ts 绑定到路由 + toast） */
export function setUnauthorizedHandler(handler: () => void): void {
  unauthorizedHandler = handler
}

export function isMockEnabled(): boolean {
  return import.meta.env.VITE_USE_MOCK === 'true'
}

/** 管理面 API 基址，默认 /admin/v1，可通过 VITE_ADMIN_API_BASE 覆盖 */
export function getApiBase(): string {
  const raw = (import.meta.env.VITE_ADMIN_API_BASE || '/admin/v1').trim()
  if (!raw) return '/admin/v1'
  const withLeadingSlash = raw.startsWith('/') ? raw : `/${raw}`
  return withLeadingSlash.replace(/\/+$/, '')
}

export type HttpMethod = 'GET' | 'POST' | 'PUT' | 'DELETE'

export interface RequestOptions {
  method: HttpMethod
  /** 以 / 开头、相对 API 基址的路径（含 query） */
  path: string
  body?: unknown
  /** 登录校验时使用：仅本次请求携带，不写入 sessionStorage */
  tokenOverride?: string
  signal?: AbortSignal
}

interface Payload {
  json?: unknown
  form?: FormData
}

function mapHttpStatusToCode(status: number): number {
  switch (status) {
    case 401:
      return AdminErrorCode.UNAUTHORIZED
    case 403:
      return AdminErrorCode.IP_FORBIDDEN
    case 413:
      return 413
    case 429:
      return AdminErrorCode.RATE_LIMITED
    case 500:
      return AdminErrorCode.INTERNAL
    default:
      return status
  }
}

interface ErrorInfo {
  /** 原始响应文本（错误体或成功响应体） */
  rawText: string
  envelope: Record<string, unknown> | null
  bodyCode?: number
  bodyMsg?: string
  retryAfterSeconds?: number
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

async function execute(options: RequestOptions, payload: Payload = {}): Promise<Response> {
  const token = options.tokenOverride ?? readToken()
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'Cache-Control': 'no-store',
  }
  if (token) headers['X-Admin-Session'] = token

  const init: RequestInit = {
    method: options.method,
    headers,
    cache: 'no-store',
    credentials: 'same-origin',
    redirect: 'follow',
    signal: options.signal,
  }
  if (payload.form !== undefined) {
    // 交给浏览器生成 multipart boundary，不能手动设置 Content-Type
    init.body = payload.form
  } else if (payload.json !== undefined) {
    headers['Content-Type'] = 'application/json'
    init.body = JSON.stringify(payload.json)
  }

  try {
    return await fetch(`${getApiBase()}${options.path}`, init)
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') throw error
    throw new AdminApiError({
      code: AdminErrorCode.NETWORK,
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
    rawText,
    envelope,
    bodyCode: typeof envelope?.code === 'number' ? envelope.code : undefined,
    bodyMsg: typeof envelope?.msg === 'string' ? envelope.msg : undefined,
    retryAfterSeconds:
      retryAfterRaw && Number.isFinite(Number(retryAfterRaw)) ? Number(retryAfterRaw) : undefined,
  }
}

/** 401 / 4011 统一清理会话并抛出 */
function throwIfUnauthorized(status: number, info: ErrorInfo): void {
  const unauthorized = status === 401 || info.bodyCode === AdminErrorCode.UNAUTHORIZED
  if (!unauthorized) return
  clearToken()
  unauthorizedHandler?.()
  throw new AdminApiError({
    code: AdminErrorCode.UNAUTHORIZED,
    httpStatus: status || 401,
    serverMessage: info.bodyMsg,
  })
}

function toAdminError(status: number, info: ErrorInfo): AdminApiError {
  if (info.bodyCode !== undefined && info.bodyCode !== AdminErrorCode.OK) {
    return new AdminApiError({
      code: info.bodyCode,
      httpStatus: status,
      serverMessage: info.bodyMsg,
      retryAfterSeconds: info.retryAfterSeconds,
    })
  }
  const init: AdminApiErrorInit = {
    code: mapHttpStatusToCode(status),
    httpStatus: status,
    serverMessage: info.bodyMsg,
    retryAfterSeconds: info.retryAfterSeconds,
  }
  return new AdminApiError(init)
}

/** 解析统一响应体，成功返回 data，失败抛出 AdminApiError（JSON / multipart 共用） */
function readEnvelopeData<T>(status: number, rawText: string, retryAfterSeconds?: number): T {
  const envelope = asRecord(parseJson(rawText))
  const info: ErrorInfo = {
    rawText,
    envelope,
    bodyCode: typeof envelope?.code === 'number' ? envelope.code : undefined,
    bodyMsg: typeof envelope?.msg === 'string' ? envelope.msg : undefined,
    retryAfterSeconds,
  }
  throwIfUnauthorized(status, info)
  if (status < 200 || status >= 300) throw toAdminError(status, info)
  if (!envelope) {
    throw new AdminApiError({
      code: AdminErrorCode.INTERNAL,
      httpStatus: status,
      serverMessage: '响应不是合法的 JSON',
    })
  }
  if (info.bodyCode !== undefined && info.bodyCode !== AdminErrorCode.OK) {
    throw toAdminError(status, info)
  }
  return (envelope as unknown as ApiEnvelope<T>).data
}

/** JSON 请求（GET / POST / DELETE） */
export async function request<T>(options: RequestOptions): Promise<T> {
  const response = await execute(options, { json: options.body })
  return readEnvelopeData<T>(response.status, await response.text())
}

/** multipart/form-data 请求（资源上传） */
export async function uploadForm<T>(path: string, form: FormData, signal?: AbortSignal): Promise<T> {
  const response = await execute({ method: 'POST', path, signal }, { form })
  const info = await readErrorInfo(response)
  throwIfUnauthorized(response.status, info)
  return readEnvelopeData<T>(response.status, info.rawText ?? '', info.retryAfterSeconds)
}

/** 批量上传进度：loaded / total 为整批已上传 / 总字节数，percent 为 0~100 整数 */
export interface UploadProgress {
  loaded: number
  total: number
  percent: number
}

/**
 * 带上传进度的 multipart/form-data POST（批量上传背景图）。
 *
 * fetch 无法读取上传进度，这里使用 XMLHttpRequest；除进度外，错误解析与会话失效处理
 * 与 request / uploadForm 完全一致（401 立即清 token 并触发全局回登录页）。
 */
export function uploadFormWithProgress<T>(
  path: string,
  form: FormData,
  onProgress?: (progress: UploadProgress) => void,
  signal?: AbortSignal,
): Promise<T> {
  return new Promise<T>((resolve, reject) => {
    const token = readToken()
    const xhr = new XMLHttpRequest()
    let settled = false

    const fail = (error: unknown): void => {
      if (settled) return
      settled = true
      reject(error)
    }
    const succeed = (value: T): void => {
      if (settled) return
      settled = true
      resolve(value)
    }

    xhr.open('POST', `${getApiBase()}${path}`, true)
    xhr.withCredentials = true
    xhr.setRequestHeader('Accept', 'application/json')
    xhr.setRequestHeader('Cache-Control', 'no-store')
    if (token) xhr.setRequestHeader('X-Admin-Session', token)

    xhr.upload.onprogress = (event) => {
      if (!onProgress) return
      const total = event.lengthComputable ? event.total : 0
      const percent = total > 0 ? Math.min(100, Math.round((event.loaded / total) * 100)) : 0
      onProgress({ loaded: event.loaded, total, percent })
    }

    xhr.onload = () => {
      try {
        const retryAfterRaw = xhr.getResponseHeader('Retry-After')
        const retryAfterSeconds =
          retryAfterRaw && Number.isFinite(Number(retryAfterRaw)) ? Number(retryAfterRaw) : undefined
        succeed(
          readEnvelopeData<T>(xhr.status, xhr.responseText, retryAfterSeconds),
        )
      } catch (error) {
        fail(error)
      }
    }
    xhr.onerror = () => {
      fail(
        new AdminApiError({
          code: AdminErrorCode.NETWORK,
          serverMessage: '网络请求失败',
        }),
      )
    }
    xhr.onabort = () => {
      fail(new DOMException('请求已取消', 'AbortError'))
    }

    if (signal) {
      if (signal.aborted) {
        xhr.abort()
        return
      }
      signal.addEventListener('abort', () => xhr.abort(), { once: true })
    }

    xhr.send(form)
  })
}

/**
 * 二进制 GET（资源内容预览）。
 * 服务端成功时直接返回图片字节；失败时返回 JSON 错误体，需要按同一套规则解析并抛出。
 */
export async function fetchBlob(path: string, signal?: AbortSignal): Promise<Blob> {
  const response = await execute({ method: 'GET', path, signal })
  const contentType = response.headers.get('Content-Type') ?? ''
  const isJson = contentType.toLowerCase().includes('application/json')
  if (response.ok && !isJson) {
    return response.blob()
  }
  const info = await readErrorInfo(response)
  throwIfUnauthorized(response.status, info)
  throw toAdminError(response.status, info)
}
