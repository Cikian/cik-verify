/**
 * 门户接口封装（唯一契约：docs/接口文档/用户端接口文档-v1.md）。
 *
 * - 真实模式：同源请求 `/portal/v1/**`，Cookie 会话；
 * - mock 模式：`VITE_USE_MOCK=true` 时走 src/api/mock.ts（仅本地演示）。
 *
 * 页面不直接 fetch，统一经由本模块，便于错误码与登录态处理保持一致。
 */
import { isMockEnabled, request } from './client'
import { mockApi } from './mock'
import type {
  AuditItem,
  AuthData,
  ChangePasswordPayload,
  CreateAppData,
  EmailCodeData,
  EmailCodePurpose,
  LoginPayload,
  MeData,
  MetaData,
  PortalApp,
  RegisterPayload,
  ResetPasswordPayload,
  RotateSecretData,
  UsageData,
} from './types'

/** GET /portal/v1/meta（公开） */
export async function fetchMeta(): Promise<MetaData> {
  if (isMockEnabled()) return mockApi.fetchMeta()
  return request<MetaData>({ method: 'GET', path: '/meta' })
}

/** POST /portal/v1/auth/email-code（公开，必须带人机验证 ticket） */
export async function sendEmailCode(payload: {
  email: string
  purpose: EmailCodePurpose
  captchaTicket: string
}): Promise<EmailCodeData> {
  if (isMockEnabled()) return mockApi.sendEmailCode(payload)
  return request<EmailCodeData>({ method: 'POST', path: '/auth/email-code', body: payload })
}

/** POST /portal/v1/auth/register（公开，成功后自动建立会话） */
export async function register(payload: RegisterPayload): Promise<AuthData> {
  if (isMockEnabled()) return mockApi.register(payload)
  return request<AuthData>({ method: 'POST', path: '/auth/register', body: payload })
}

/** POST /portal/v1/auth/login（公开；风控触发时需 captchaTicket） */
export async function login(payload: LoginPayload): Promise<AuthData> {
  if (isMockEnabled()) return mockApi.login(payload)
  return request<AuthData>({ method: 'POST', path: '/auth/login', body: payload })
}

/** POST /portal/v1/auth/password/reset（公开，找回密码） */
export async function resetPassword(payload: ResetPasswordPayload): Promise<boolean> {
  if (isMockEnabled()) return mockApi.resetPassword(payload)
  return request<boolean>({ method: 'POST', path: '/auth/password/reset', body: payload })
}

/** GET /portal/v1/auth/me（登录态探测；401 不触发全局跳转） */
export async function fetchMe(signal?: AbortSignal): Promise<MeData> {
  if (isMockEnabled()) return mockApi.fetchMe()
  return request<MeData>({ method: 'GET', path: '/auth/me', signal, silentUnauthorized: true })
}

/** POST /portal/v1/auth/logout */
export async function logout(): Promise<boolean> {
  if (isMockEnabled()) return mockApi.logout()
  return request<boolean>({ method: 'POST', path: '/auth/logout' })
}

/** POST /portal/v1/auth/logout-all */
export async function logoutAll(): Promise<boolean> {
  if (isMockEnabled()) return mockApi.logoutAll()
  return request<boolean>({ method: 'POST', path: '/auth/logout-all' })
}

/** POST /portal/v1/auth/password（登录后改密） */
export async function changePassword(payload: ChangePasswordPayload): Promise<boolean> {
  if (isMockEnabled()) return mockApi.changePassword(payload)
  return request<boolean>({ method: 'POST', path: '/auth/password', body: payload })
}

/** GET /portal/v1/audit?limit=20 */
export async function fetchAudit(limit = 20, signal?: AbortSignal): Promise<AuditItem[]> {
  if (isMockEnabled()) return mockApi.fetchAudit(limit)
  const safeLimit = Math.min(Math.max(Math.trunc(limit), 1), 50)
  return request<AuditItem[]>({ method: 'GET', path: `/audit?limit=${safeLimit}`, signal })
}

/** GET /portal/v1/apps */
export async function fetchApps(signal?: AbortSignal): Promise<PortalApp[]> {
  if (isMockEnabled()) return mockApi.fetchApps()
  return request<PortalApp[]>({ method: 'GET', path: '/apps', signal })
}

/** POST /portal/v1/apps（secret 只返回一次） */
export async function createApp(name: string): Promise<CreateAppData> {
  if (isMockEnabled()) return mockApi.createApp(name)
  return request<CreateAppData>({ method: 'POST', path: '/apps', body: { name } })
}

/** GET /portal/v1/apps/{appId} */
export async function fetchApp(appId: string, signal?: AbortSignal): Promise<PortalApp> {
  if (isMockEnabled()) return mockApi.fetchApp(appId)
  return request<PortalApp>({ method: 'GET', path: `/apps/${encodeURIComponent(appId)}`, signal })
}

/** PUT /portal/v1/apps/{appId}（仅改名） */
export async function renameApp(appId: string, name: string): Promise<PortalApp> {
  if (isMockEnabled()) return mockApi.renameApp(appId, name)
  return request<PortalApp>({
    method: 'PUT',
    path: `/apps/${encodeURIComponent(appId)}`,
    body: { name },
  })
}

/** POST /portal/v1/apps/{appId}/enable */
export async function enableApp(appId: string): Promise<PortalApp> {
  if (isMockEnabled()) return mockApi.setAppEnabled(appId, true)
  return request<PortalApp>({
    method: 'POST',
    path: `/apps/${encodeURIComponent(appId)}/enable`,
  })
}

/** POST /portal/v1/apps/{appId}/disable */
export async function disableApp(appId: string): Promise<PortalApp> {
  if (isMockEnabled()) return mockApi.setAppEnabled(appId, false)
  return request<PortalApp>({
    method: 'POST',
    path: `/apps/${encodeURIComponent(appId)}/disable`,
  })
}

/** POST /portal/v1/apps/{appId}/rotate-secret（secret 只返回一次） */
export async function rotateSecret(appId: string): Promise<RotateSecretData> {
  if (isMockEnabled()) return mockApi.rotateSecret(appId)
  return request<RotateSecretData>({
    method: 'POST',
    path: `/apps/${encodeURIComponent(appId)}/rotate-secret`,
  })
}

/** DELETE /portal/v1/apps/{appId} */
export async function deleteApp(appId: string): Promise<boolean> {
  if (isMockEnabled()) return mockApi.deleteApp(appId)
  return request<boolean>({ method: 'DELETE', path: `/apps/${encodeURIComponent(appId)}` })
}

/** GET /portal/v1/apps/{appId}/usage?from=YYYY-MM-DD&to=YYYY-MM-DD */
export async function fetchUsage(
  appId: string,
  from: string,
  to: string,
  signal?: AbortSignal,
): Promise<UsageData> {
  if (isMockEnabled()) return mockApi.fetchUsage(appId, from, to)
  const query = new URLSearchParams({ from, to }).toString()
  return request<UsageData>({
    method: 'GET',
    path: `/apps/${encodeURIComponent(appId)}/usage?${query}`,
    signal,
  })
}
