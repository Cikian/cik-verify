/**
 * 门户会话状态（Cookie 会话，前端只缓存用户信息，不接触会话凭据）。
 *
 * - `ensureSession()`：首次访问控制台时通过 `GET /auth/me` 探测登录态；
 * - `applyAuth()`：登录/注册成功后写入；
 * - `clearSession()`：退出、401、会话失效时清空；
 * - `refresh()`：强制刷新（登录后拿 appCount、修改密码后刷新）。
 */
import { computed, readonly, ref } from 'vue'
import { PortalErrorCode, isPortalApiError } from '@/api/errors'
import { fetchMe, login as apiLogin, register as apiRegister } from '@/api/portal'
import type { AuthData, MeData, Plan, PortalUser } from '@/api/types'

const user = ref<PortalUser | null>(null)
const appCount = ref(0)
const sessionExpiresAt = ref<string | null>(null)
/** 是否已经确认过登录态（true 时未登录即确定未登录，不再重复请求） */
const resolved = ref(false)

let inflight: Promise<boolean> | null = null

const isAuthenticated = computed(() => user.value !== null)
const plan = computed<Plan | null>(() => user.value?.plan ?? null)

function applyMe(data: MeData): void {
  user.value = data.user
  appCount.value = data.appCount
  sessionExpiresAt.value = data.sessionExpiresAt
  resolved.value = true
}

function applyAuth(result: AuthData): void {
  user.value = result.user
  sessionExpiresAt.value = result.sessionExpiresAt
  resolved.value = true
}

function setAppCount(value: number): void {
  appCount.value = Math.max(0, Math.trunc(value))
}

function clearSession(): void {
  user.value = null
  appCount.value = 0
  sessionExpiresAt.value = null
  resolved.value = true
}

/**
 * 确保登录态已知。
 * - 已确认过则直接返回缓存结果；
 * - 未登录返回 false（401 属于正常探测结果，不触发全局失效处理）；
 * - 网络等其它错误向上抛出，由调用方决定提示。
 */
async function ensureSession(force = false): Promise<boolean> {
  if (resolved.value && !force && !inflight) return user.value !== null
  if (inflight) return inflight
  inflight = (async () => {
    try {
      const data = await fetchMe()
      applyMe(data)
      return true
    } catch (error) {
      if (isPortalApiError(error) && error.code === PortalErrorCode.UNAUTHORIZED) {
        clearSession()
        return false
      }
      throw error
    } finally {
      inflight = null
    }
  })()
  return inflight
}

/** 强制刷新（会请求 /auth/me，401 时返回 false） */
async function refresh(): Promise<boolean> {
  return ensureSession(true)
}

/** 登录（风控时由调用方补 captchaTicket 重试） */
async function signIn(email: string, password: string, captchaTicket?: string): Promise<AuthData> {
  const result = await apiLogin({ email, password, ...(captchaTicket ? { captchaTicket } : {}) })
  applyAuth(result)
  return result
}

/** 注册（成功后自动建立会话） */
async function signUp(payload: {
  email: string
  code: string
  password: string
  nickname?: string
}): Promise<AuthData> {
  const result = await apiRegister(payload)
  applyAuth(result)
  return result
}

export function useSession() {
  return {
    user: readonly(user),
    appCount: readonly(appCount),
    sessionExpiresAt: readonly(sessionExpiresAt),
    resolved: readonly(resolved),
    isAuthenticated,
    plan,
    ensureSession,
    refresh,
    signIn,
    signUp,
    applyMe,
    applyAuth,
    setAppCount,
    clearSession,
  }
}
