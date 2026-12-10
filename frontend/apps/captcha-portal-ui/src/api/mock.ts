/**
 * 离线 mock（仅本地演示 / 后端未就绪时使用）。
 *
 * 开启方式：`.env.development.local` 写入 `VITE_USE_MOCK=true`。
 * 完全按 docs/接口文档/用户端接口文档-v1.md 的响应结构模拟，便于在没有
 * captcha-server 的情况下走通「注册 → 登录 → 创建应用 → 改密」UI 流程。
 *
 * mock 约定（仅 mock 生效，真实接口以契约为准）：
 * - 邮箱验证码固定 `123456`；
 * - 注册/登录/改密密码需 8~64 位且同时包含字母与数字；
 * - 登录密码输入 `4104` 可模拟「需要人机验证」，补一次验证码后成功；
 * - 同一邮箱连续输错 3 次要求人机验证、5 次锁定；
 * - 应用创建受体验版 maxApps=1 限制，第二个应用返回 4106。
 */
import { PortalApiError, PortalErrorCode } from './errors'
import {
  CAPTCHA_TYPE_FALLBACK,
  type AppUsageToday,
  type AuditItem,
  type AuthData,
  type ChangePasswordPayload,
  type CreateAppData,
  type EmailCodeData,
  type EmailCodePurpose,
  type LoginPayload,
  type MeData,
  type MetaData,
  type Plan,
  type PortalApp,
  type PortalUser,
  type RegisterPayload,
  type ResetPasswordPayload,
  type RotateSecretData,
  type UsageData,
  type UsageItem,
} from './types'

const MOCK_SESSION_KEY = 'ck_portal_mock_uid'
const MOCK_CODE = '123456'

const TRIAL_PLAN: Plan = {
  code: 'TRIAL',
  name: '体验版',
  description: '免费体验，适合个人项目验证',
  maxApps: 1,
  allowedTypes: ['SLIDER', 'ROTATE'],
  quotas: { challengePerMinute: 30, verifyPerMinute: 60, challengePerDay: 5000 },
  ticketTtlSeconds: 120,
  current: true,
}

interface MockUserRecord {
  id: number
  email: string
  nickname: string
  password: string
  createdAt: string
  lastLoginAt: string
  emailVerified: boolean
}

interface MockStore {
  users: Map<string, MockUserRecord>
  apps: Map<string, PortalApp>
  secrets: Map<string, string>
  /** appId → 归属用户 id */
  owners: Map<string, number>
  audit: AuditItem[]
  loginFailures: Map<string, number>
  sequence: number
}

const store: MockStore = {
  users: new Map(),
  apps: new Map(),
  secrets: new Map(),
  owners: new Map(),
  audit: [],
  loginFailures: new Map(),
  sequence: 0,
}

/**
 * 预置演示账号（仅 mock 模式）：
 * 邮箱 demo@cikverify.dev / 密码 Demo12345，并预置一个体验版应用，便于本地查看控制台。
 */
const DEMO_EMAIL = 'demo@cikverify.dev'
const DEMO_PASSWORD = 'Demo12345'

function seedDemoData(): void {
  if (store.users.size > 0) return
  const createdAt = new Date(Date.now() - 3 * 24 * 3600 * 1000).toISOString()
  const demoUser: MockUserRecord = {
    id: 1,
    email: DEMO_EMAIL,
    nickname: '演示用户',
    password: DEMO_PASSWORD,
    createdAt,
    lastLoginAt: createdAt,
    emailVerified: true,
  }
  store.users.set(DEMO_EMAIL, demoUser)
  store.sequence = 1

  const appId = 'ckdemo0001'
  store.apps.set(appId, {
    appId,
    name: '演示商城',
    enabled: true,
    allowedTypes: [...TRIAL_PLAN.allowedTypes],
    defaultType: 'SLIDER',
    quotas: { ...TRIAL_PLAN.quotas },
    ticketTtlSeconds: TRIAL_PLAN.ticketTtlSeconds ?? 120,
    planCode: TRIAL_PLAN.code,
    createdAt,
    updatedAt: createdAt,
    usageToday: { challenge: 0, verify: 0 },
  })
  store.secrets.set(appId, randomSecret())
  store.owners.set(appId, demoUser.id)
  store.audit.unshift({
    action: 'APP_CREATE',
    actionLabel: '创建应用',
    target: appId,
    ip: '127.0.0.1',
    createdAt,
  })
}

seedDemoData()

let sessionUserId: number | null = readMockSession()

function readMockSession(): number | null {
  try {
    const raw = window.sessionStorage.getItem(MOCK_SESSION_KEY)
    const id = raw ? Number(raw) : NaN
    return Number.isInteger(id) && id > 0 ? id : null
  } catch {
    return null
  }
}

function writeMockSession(userId: number | null): void {
  sessionUserId = userId
  try {
    if (userId === null) window.sessionStorage.removeItem(MOCK_SESSION_KEY)
    else window.sessionStorage.setItem(MOCK_SESSION_KEY, String(userId))
  } catch {
    // sessionStorage 不可用时仅保留内存态
  }
}

function delay(ms = 180): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

function fail(code: number, message: string, data?: unknown): never {
  throw new PortalApiError({ code, httpStatus: httpStatusFor(code), serverMessage: message, data })
}

function httpStatusFor(code: number): number {
  if (code === PortalErrorCode.UNAUTHORIZED) return 401
  if (code === PortalErrorCode.FORBIDDEN || code === PortalErrorCode.ACCOUNT_DISABLED) return 403
  if (code === PortalErrorCode.NOT_FOUND) return 404
  if (code === PortalErrorCode.RATE_LIMITED) return 429
  if (code === PortalErrorCode.INTERNAL) return 500
  if (code === PortalErrorCode.BAD_REQUEST) return 400
  return 200
}

function nowIso(): string {
  return new Date().toISOString()
}

function currentUserRecord(): MockUserRecord {
  const user = sessionUserId === null ? null : findByUserId(sessionUserId)
  if (!user) fail(PortalErrorCode.UNAUTHORIZED, '未登录或会话已过期')
  return user
}

function findByUserId(id: number): MockUserRecord | null {
  for (const user of store.users.values()) {
    if (user.id === id) return user
  }
  return null
}

function toPortalUser(record: MockUserRecord): PortalUser {
  return {
    id: record.id,
    email: record.email,
    nickname: record.nickname,
    plan: TRIAL_PLAN,
    createdAt: record.createdAt,
    lastLoginAt: record.lastLoginAt,
    emailVerified: record.emailVerified,
  }
}

function sessionExpiry(): string {
  return new Date(Date.now() + 7 * 24 * 3600 * 1000).toISOString()
}

function authData(record: MockUserRecord): AuthData {
  return { user: toPortalUser(record), sessionExpiresAt: sessionExpiry() }
}

function normalizeEmail(value: string): string {
  return value.trim().toLowerCase()
}

function assertEmail(value: string): string {
  const email = normalizeEmail(value)
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) fail(PortalErrorCode.BAD_REQUEST, '邮箱格式非法')
  return email
}

function assertPassword(value: string): string {
  if (value.length < 8 || value.length > 64) {
    fail(PortalErrorCode.BAD_REQUEST, '密码长度需为 8~64 位')
  }
  if (!/[A-Za-z]/.test(value) || !/\d/.test(value)) {
    fail(PortalErrorCode.BAD_REQUEST, '密码必须同时包含字母和数字')
  }
  return value
}

function assertCode(code: string): void {
  if (!/^\d{6}$/.test(code.trim()) || code.trim() !== MOCK_CODE) {
    fail(PortalErrorCode.EMAIL_CODE_INVALID, '邮箱验证码错误或已过期')
  }
}

function appCount(): number {
  const userId = sessionUserId
  if (userId === null) return 0
  let count = 0
  for (const ownerId of store.owners.values()) {
    if (ownerId === userId) count += 1
  }
  return count
}

function recordAudit(action: string, actionLabel: string, target: string): void {
  store.audit.unshift({
    action,
    actionLabel,
    target,
    ip: '127.0.0.1',
    createdAt: nowIso(),
  })
  if (store.audit.length > 50) store.audit.length = 50
}

function randomAppId(): string {
  const alphabet = 'abcdefghijklmnopqrstuvwxyz0123456789'
  let id = 'ck'
  for (let index = 0; index < 8; index += 1) {
    id += alphabet[Math.floor(Math.random() * alphabet.length)]
  }
  return id
}

function randomSecret(): string {
  const alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_'
  let value = ''
  for (let index = 0; index < 43; index += 1) {
    value += alphabet[Math.floor(Math.random() * alphabet.length)]
  }
  return value
}

function hash(value: string): number {
  let result = 2166136261
  for (let index = 0; index < value.length; index += 1) {
    result ^= value.charCodeAt(index)
    result = Math.imul(result, 16777619)
  }
  return result >>> 0
}

function usageFor(appId: string, date: string): AppUsageToday {
  const seed = hash(`${appId}:${date}`)
  const challenge = seed % 140
  return { challenge, verify: Math.floor(challenge * (0.55 + ((seed >> 8) % 35) / 100)) }
}

function todayKey(): string {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(
    now.getDate(),
  ).padStart(2, '0')}`
}

function toPortalApp(app: PortalApp): PortalApp {
  return { ...app, usageToday: usageFor(app.appId, todayKey()) }
}

function isOwnedBy(appId: string, userId: number): boolean {
  return store.owners.get(appId) === userId
}

function requireApp(appId: string): PortalApp {
  const user = currentUserRecord()
  const app = store.apps.get(appId)
  if (!app || !isOwnedBy(appId, user.id)) {
    fail(PortalErrorCode.NOT_FOUND, '应用不存在')
  }
  return toPortalApp(app)
}

function assertAppName(name: string): string {
  const trimmed = name.trim()
  if (trimmed.length < 1 || trimmed.length > 40) {
    fail(PortalErrorCode.BAD_REQUEST, '应用名称需为 1~40 个字符')
  }
  if (!/^[\u4e00-\u9fa5A-Za-z0-9 ._-]+$/.test(trimmed)) {
    fail(PortalErrorCode.BAD_REQUEST, '应用名称只能包含中文、字母、数字、空格与 - _ .')
  }
  return trimmed
}

function daysBetween(from: string, to: string): string[] {
  const result: string[] = []
  const start = new Date(`${from}T00:00:00`)
  const end = new Date(`${to}T00:00:00`)
  if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime()) || end < start) {
    fail(PortalErrorCode.BAD_REQUEST, '时间范围非法')
  }
  const cursor = new Date(start)
  while (cursor <= end && result.length <= 32) {
    const key = `${cursor.getFullYear()}-${String(cursor.getMonth() + 1).padStart(2, '0')}-${String(
      cursor.getDate(),
    ).padStart(2, '0')}`
    result.push(key)
    cursor.setDate(cursor.getDate() + 1)
  }
  return result
}

/** mock API：签名与 portal.ts 中真实接口一致（不含请求选项） */
export const mockApi = {
  async fetchMeta(): Promise<MetaData> {
    await delay(120)
    return {
      service: {
        name: 'CikVerify',
        version: '1.0.0-mock',
        supportEmail: 'noreply@cikian.cn',
        docsPath: '/console/docs',
      },
      captchaTypes: CAPTCHA_TYPE_FALLBACK,
      plans: [TRIAL_PLAN],
    }
  },

  async sendEmailCode(payload: {
    email: string
    purpose: EmailCodePurpose
    captchaTicket: string
  }): Promise<EmailCodeData> {
    await delay()
    const email = assertEmail(payload.email)
    if (!payload.captchaTicket) fail(PortalErrorCode.CAPTCHA_TICKET_INVALID, '人机验证 ticket 无效')
    if (payload.purpose === 'REGISTER' && store.users.has(email)) {
      fail(PortalErrorCode.EMAIL_TAKEN, '该邮箱已注册')
    }
    return { expiresInSeconds: 600, resendAfterSeconds: 60 }
  },

  async register(payload: RegisterPayload): Promise<AuthData> {
    await delay(240)
    const email = assertEmail(payload.email)
    assertCode(payload.code)
    const password = assertPassword(payload.password)
    if (store.users.has(email)) fail(PortalErrorCode.EMAIL_TAKEN, '该邮箱已注册')

    store.sequence += 1
    const record: MockUserRecord = {
      id: store.sequence,
      email,
      nickname: payload.nickname?.trim() || email.split('@')[0] || '用户',
      password,
      createdAt: nowIso(),
      lastLoginAt: nowIso(),
      emailVerified: true,
    }
    store.users.set(email, record)
    writeMockSession(record.id)
    recordAudit('REGISTER', '注册账号', email)
    return authData(record)
  },

  async login(payload: LoginPayload): Promise<AuthData> {
    await delay(220)
    const email = assertEmail(payload.email)
    const record = store.users.get(email)
    if (!record) fail(PortalErrorCode.CREDENTIALS_INVALID, '邮箱或密码错误')

    const failures = store.loginFailures.get(email) ?? 0
    if (failures >= 5) fail(PortalErrorCode.ACCOUNT_LOCKED, '尝试次数过多，账号临时锁定')
    if ((failures >= 3 || payload.password === '4104') && !payload.captchaTicket) {
      fail(PortalErrorCode.CAPTCHA_REQUIRED, '需要先完成人机验证')
    }
    if (payload.password !== record.password) {
      store.loginFailures.set(email, failures + 1)
      fail(PortalErrorCode.CREDENTIALS_INVALID, '邮箱或密码错误')
    }

    store.loginFailures.delete(email)
    record.lastLoginAt = nowIso()
    writeMockSession(record.id)
    recordAudit('LOGIN', '登录', email)
    return authData(record)
  },

  async resetPassword(payload: ResetPasswordPayload): Promise<boolean> {
    await delay(240)
    const email = assertEmail(payload.email)
    assertCode(payload.code)
    const password = assertPassword(payload.password)
    const record = store.users.get(email)
    if (!record) fail(PortalErrorCode.EMAIL_CODE_INVALID, '邮箱验证码错误或已过期')
    record.password = password
    writeMockSession(null)
    recordAudit('PASSWORD_RESET', '重置密码', email)
    return true
  },

  async fetchMe(): Promise<MeData> {
    await delay(120)
    const record = currentUserRecord()
    return {
      user: toPortalUser(record),
      appCount: appCount(),
      sessionExpiresAt: sessionExpiry(),
    }
  },

  async logout(): Promise<boolean> {
    await delay(120)
    const record = currentUserRecord()
    recordAudit('LOGOUT', '退出登录', record.email)
    writeMockSession(null)
    return true
  },

  async logoutAll(): Promise<boolean> {
    await delay(160)
    const record = currentUserRecord()
    recordAudit('LOGOUT_ALL', '退出所有设备', record.email)
    writeMockSession(null)
    return true
  },

  async changePassword(payload: ChangePasswordPayload): Promise<boolean> {
    await delay(240)
    const record = currentUserRecord()
    if (payload.currentPassword !== record.password) {
      fail(PortalErrorCode.CREDENTIALS_INVALID, '当前密码错误')
    }
    record.password = assertPassword(payload.newPassword)
    recordAudit('PASSWORD_CHANGE', '修改密码', record.email)
    return true
  },

  async fetchAudit(limit = 20): Promise<AuditItem[]> {
    await delay(140)
    currentUserRecord()
    return store.audit.slice(0, Math.min(Math.max(limit, 1), 50))
  },

  async fetchApps(): Promise<PortalApp[]> {
    await delay(160)
    const user = currentUserRecord()
    const apps: PortalApp[] = []
    for (const app of store.apps.values()) {
      if (isOwnedBy(app.appId, user.id)) apps.push(toPortalApp(app))
    }
    return apps.sort((a, b) => (a.createdAt < b.createdAt ? 1 : -1))
  },

  async createApp(name: string): Promise<CreateAppData> {
    await delay(260)
    const user = currentUserRecord()
    const appName = assertAppName(name)
    if (appCount() >= TRIAL_PLAN.maxApps) {
      fail(PortalErrorCode.APP_LIMIT_REACHED, '应用数量已达套餐上限', { maxApps: TRIAL_PLAN.maxApps })
    }
    let appId = randomAppId()
    while (store.apps.has(appId)) appId = randomAppId()
    const secret = randomSecret()
    const now = nowIso()
    const app: PortalApp = {
      appId,
      name: appName,
      enabled: true,
      allowedTypes: [...TRIAL_PLAN.allowedTypes],
      defaultType: 'SLIDER',
      quotas: { ...TRIAL_PLAN.quotas },
      ticketTtlSeconds: TRIAL_PLAN.ticketTtlSeconds ?? 120,
      planCode: TRIAL_PLAN.code,
      createdAt: now,
      updatedAt: now,
      usageToday: usageFor(appId, todayKey()),
    }
    store.apps.set(appId, app)
    store.secrets.set(appId, secret)
    store.owners.set(appId, user.id)
    recordAudit('APP_CREATE', '创建应用', appId)
    return { app, secret }
  },

  async fetchApp(appId: string): Promise<PortalApp> {
    await delay(140)
    return requireApp(appId)
  },

  async renameApp(appId: string, name: string): Promise<PortalApp> {
    await delay(200)
    requireApp(appId)
    const stored = store.apps.get(appId)
    if (!stored) fail(PortalErrorCode.NOT_FOUND, '应用不存在')
    stored.name = assertAppName(name)
    stored.updatedAt = nowIso()
    recordAudit('APP_RENAME', '重命名应用', appId)
    return toPortalApp(stored)
  },

  async setAppEnabled(appId: string, enabled: boolean): Promise<PortalApp> {
    await delay(180)
    requireApp(appId)
    const stored = store.apps.get(appId)
    if (!stored) fail(PortalErrorCode.NOT_FOUND, '应用不存在')
    stored.enabled = enabled
    stored.updatedAt = nowIso()
    recordAudit(enabled ? 'APP_ENABLE' : 'APP_DISABLE', enabled ? '启用应用' : '停用应用', appId)
    return toPortalApp(stored)
  },

  async rotateSecret(appId: string): Promise<RotateSecretData> {
    await delay(260)
    requireApp(appId)
    const secret = randomSecret()
    store.secrets.set(appId, secret)
    recordAudit('APP_ROTATE_SECRET', '轮换密钥', appId)
    return {
      appId,
      secret,
      secretType: 'current',
      createdAt: nowIso(),
      previousSecretExpiresAt: new Date(Date.now() + 7 * 24 * 3600 * 1000).toISOString(),
    }
  },

  async deleteApp(appId: string): Promise<boolean> {
    await delay(220)
    requireApp(appId)
    store.apps.delete(appId)
    store.secrets.delete(appId)
    store.owners.delete(appId)
    recordAudit('APP_DELETE', '删除应用', appId)
    return true
  },

  async fetchUsage(appId: string, from: string, to: string): Promise<UsageData> {
    await delay(180)
    requireApp(appId)
    const items: UsageItem[] = daysBetween(from, to).map((date) => ({
      date,
      ...usageFor(appId, date),
    }))
    return { appId, items }
  },
}
