/**
 * 离线 mock 适配器（仅在 VITE_USE_MOCK=true 时启用）。
 * 目的：服务端未就绪时页面可完整运行；所有字段严格遵循 docs/接口文档/管理接口文档-v1.md。
 * 注意：mock 数据只存在于内存，不写 localStorage / 不参与构建产物业务逻辑。
 */
import type { UploadProgress } from './client'
import { AdminApiError, AdminErrorCode } from './errors'
import {
  APP_QUOTA_MAX,
  AUDIT_ACTION_LABELS,
  BUILTIN_TRIAL_PLAN_CODE,
  PLAN_CODE_PATTERN,
  PLAN_MAX_APPS_MAX,
  PLAN_MAX_APPS_MIN,
  RESOURCE_BATCH_MAX_FILES,
  RESOURCE_BATCH_MAX_TOTAL_BYTES,
  RESOURCE_CAPTCHA_TYPES,
  RESOURCE_MAX_UPLOAD_BYTES,
  TICKET_TTL_MAX,
  TICKET_TTL_MIN,
  type AdminApp,
  type AdminLoginResult,
  type AdminSessionInfo,
  type AdminUser,
  type AppPayload,
  type AppToggleResult,
  type AuditItem,
  type AuditListQuery,
  type BatchUploadError,
  type BatchUploadInput,
  type BatchUploadResult,
  type BatchUploadResultItem,
  type CreateAppPayload,
  type CreateAppResult,
  type CreatePlanPayload,
  type OverviewData,
  type PageResult,
  type Plan,
  type PlanPayload,
  type PlanUpdateResult,
  type ReloadResult,
  type ResourceItem,
  type ResourceSettings,
  type ResourceUploadInput,
  type RotateSecretResult,
  type UsageItem,
  type UsageResult,
  type UserAppItem,
  type UserDetailResult,
  type UserListQuery,
  type UserPlanResult,
} from './types'
import { isValidIpOrCidr, validateOssThumbnailSuffix } from '@/utils/validation'

const MOCK_VERSION = '1.0.0'
const startedAtMs = Date.now() - 1000 * 60 * 60 * 26 - 1000 * 60 * 12
const APP_ID_PATTERN = /^[a-z0-9][a-z0-9_-]{2,31}$/

interface MockState {
  apps: AdminApp[]
  resources: ResourceItem[]
  resourceSettings: ResourceSettings
  users: AdminUser[]
  plans: Plan[]
  audit: AuditItem[]
  nextResourceId: number
  nextUserId: number
  nextAuditId: number
  nextPlanSortOrder: number
  reloadCount: number
  serverOffsetSeconds: number
}

/** mock 环境下保存本地资源的上传字节（真实服务端保存到磁盘） */
const resourceBlobs = new Map<number, Blob>()

/** mock 登录用户（仅内存） */
let mockLoggedInUser = ''

function daysAgoIso(days: number, hour = 10, minute = 0): string {
  const date = new Date()
  date.setDate(date.getDate() - days)
  date.setHours(hour, minute, 0, 0)
  return date.toISOString()
}

function seedUsers(): AdminUser[] {
  const seeds: Array<
    [email: string, nickname: string, planCode: string, status: string, verified: boolean, createdDays: number, lastLoginDays: number | null]
  > = [
    ['user@example.com', '小明', 'TRIAL', 'ACTIVE', true, 26, 0],
    ['lihua@example.com', '李华', 'PRO', 'ACTIVE', true, 21, 1],
    ['zhangwei@example.com', '张伟', 'TRIAL', 'DISABLED', true, 19, 12],
    ['wangfang@example.com', '王芳', 'PRO', 'ACTIVE', true, 16, 0],
    ['chenjie@example.com', '陈杰', 'ENTERPRISE', 'ACTIVE', true, 14, 2],
    ['zhaomin@example.com', '赵敏', 'TRIAL', 'ACTIVE', false, 12, 5],
    ['sunli@example.com', '孙丽', 'PRO', 'DISABLED', true, 11, 30],
    ['zhouqiang@example.com', '周强', 'TRIAL', 'ACTIVE', true, 9, 3],
    ['wuyan@example.com', '吴艳', 'PRO', 'ACTIVE', true, 8, 1],
    ['zhengkai@example.com', '郑凯', 'TRIAL', 'ACTIVE', true, 7, null],
    ['fenglin@example.com', '冯琳', 'ENTERPRISE', 'ACTIVE', true, 5, 0],
    ['xudong@example.com', '徐东', 'TRIAL', 'DISABLED', false, 4, 16],
    ['hanmei@example.com', '韩梅', 'PRO', 'ACTIVE', true, 2, 0],
    ['guoqiang@example.com', '郭强', 'TRIAL', 'ACTIVE', true, 1, null],
  ]
  return seeds.map(([email, nickname, planCode, status, verified, createdDays, lastLoginDays], index) => ({
    id: index + 1,
    email,
    nickname,
    planCode,
    planName: '',
    status,
    emailVerified: verified,
    appCount: 0,
    createdAt: daysAgoIso(createdDays, 9 + (index % 8), (index * 7) % 60),
    lastLoginAt: lastLoginDays === null ? null : daysAgoIso(lastLoginDays, 20, (index * 11) % 60),
  }))
}

const state: MockState = {
  reloadCount: 0,
  serverOffsetSeconds: 0,
  nextResourceId: 10,
  nextUserId: 15,
  nextAuditId: 1000,
  nextPlanSortOrder: 40,
  resources: [],
  resourceSettings: { ossThumbnailSuffix: '' },
  plans: [
    {
      code: 'TRIAL',
      name: '体验版',
      description: '免费体验，适合个人项目验证',
      maxApps: 1,
      allowedTypes: ['SLIDER', 'ROTATE'],
      quotas: { challengePerMinute: 30, verifyPerMinute: 60, challengePerDay: 5000 },
      ticketTtlSeconds: 120,
      enabled: true,
      sortOrder: 10,
      userCount: 0,
      appCount: 0,
      builtin: true,
    },
    {
      code: 'PRO',
      name: '专业版',
      description: '面向成长型业务，支持四种图片验证码与更高配额',
      maxApps: 10,
      allowedTypes: ['SLIDER', 'ROTATE', 'CONCAT', 'WORD_IMAGE_CLICK'],
      quotas: { challengePerMinute: 200, verifyPerMinute: 400, challengePerDay: 100000 },
      ticketTtlSeconds: 120,
      enabled: true,
      sortOrder: 20,
      userCount: 0,
      appCount: 0,
      builtin: false,
    },
    {
      code: 'ENTERPRISE',
      name: '企业版',
      description: '全部验证码类型与高配额，适合生产环境',
      maxApps: 100,
      allowedTypes: ['SLIDER', 'ROTATE', 'CONCAT', 'WORD_IMAGE_CLICK', 'POW'],
      quotas: { challengePerMinute: 2000, verifyPerMinute: 4000, challengePerDay: 2000000 },
      ticketTtlSeconds: 180,
      enabled: true,
      sortOrder: 30,
      userCount: 0,
      appCount: 0,
      builtin: false,
    },
  ],
  users: seedUsers(),
  audit: [],
  apps: [
    {
      appId: 'ck-shop',
      name: '商城验证码',
      ownerUserId: 1,
      ownerEmail: 'user@example.com',
      planCode: 'TRIAL',
      source: 'PORTAL',
      enabled: true,
      allowedTypes: ['SLIDER', 'ROTATE', 'WORD_IMAGE_CLICK'],
      defaultType: 'SLIDER',
      quotas: { challengePerMinute: 60, verifyPerMinute: 120, challengePerDay: 20000 },
      allowedIps: [],
      ticketTtlSeconds: 120,
      secretConfigured: true,
      previousSecretActiveUntil: null,
    },
    {
      appId: 'ck-blog',
      name: '博客站点',
      ownerUserId: 2,
      ownerEmail: 'lihua@example.com',
      planCode: 'PRO',
      source: 'PORTAL',
      enabled: false,
      allowedTypes: ['SLIDER', 'CONCAT'],
      defaultType: 'CONCAT',
      quotas: { challengePerMinute: 30, verifyPerMinute: 60, challengePerDay: 5000 },
      allowedIps: ['10.0.0.0/8'],
      ticketTtlSeconds: 120,
      secretConfigured: false,
      previousSecretActiveUntil: null,
    },
    {
      appId: 'ck-docs',
      name: '文档站',
      ownerUserId: 4,
      ownerEmail: 'wangfang@example.com',
      planCode: 'PRO',
      source: 'PORTAL',
      enabled: true,
      allowedTypes: ['SLIDER', 'ROTATE', 'CONCAT', 'WORD_IMAGE_CLICK'],
      defaultType: 'ROTATE',
      quotas: { challengePerMinute: 200, verifyPerMinute: 400, challengePerDay: 100000 },
      allowedIps: [],
      ticketTtlSeconds: 120,
      secretConfigured: true,
      previousSecretActiveUntil: null,
    },
    {
      appId: 'ck-legacy',
      name: 'ck-legacy',
      ownerUserId: null,
      ownerEmail: null,
      planCode: null,
      source: 'ADMIN',
      enabled: true,
      allowedTypes: ['SLIDER', 'ROTATE', 'CONCAT', 'WORD_IMAGE_CLICK', 'POW'],
      defaultType: 'SLIDER',
      quotas: { challengePerMinute: 60, verifyPerMinute: 120, challengePerDay: 20000 },
      allowedIps: [],
      ticketTtlSeconds: 120,
      secretConfigured: true,
      previousSecretActiveUntil: null,
    },
  ],
}

function sleep(ms: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

function randomLatency(): Promise<void> {
  return sleep(120 + Math.floor(Math.random() * 180))
}

/** 登录校验时模拟服务端常量时间比较：长度不足或字面量 invalid 视为未授权 */
function assertMockToken(token: string | undefined): void {
  if (token === undefined) return
  if (token.length < 8 || token === 'invalid') {
    throw new AdminApiError({
      code: AdminErrorCode.UNAUTHORIZED,
      httpStatus: 401,
      serverMessage: '管理端未授权',
    })
  }
}

function nowIso(): string {
  return new Date(Date.now() + state.serverOffsetSeconds * 1000).toISOString()
}

function findApp(appId: string): AdminApp {
  const app = state.apps.find((item) => item.appId === appId)
  if (!app) {
    throw new AdminApiError({
      code: AdminErrorCode.BAD_REQUEST,
      httpStatus: 400,
      serverMessage: `应用不存在：${appId}`,
    })
  }
  return app
}

function cloneApp(app: AdminApp): AdminApp {
  return {
    ...app,
    allowedTypes: [...app.allowedTypes],
    quotas: { ...app.quotas },
    allowedIps: [...app.allowedIps],
  }
}

function assertAppPayload(payload: AppPayload): void {
  const fail = (message: string): never => {
    throw new AdminApiError({ code: AdminErrorCode.BAD_REQUEST, httpStatus: 400, serverMessage: message })
  }
  const allowedTypes = Array.isArray(payload.allowedTypes) ? payload.allowedTypes : []
  if (allowedTypes.length === 0) fail('allowedTypes 不能为空')
  const knownTypes = ['SLIDER', 'ROTATE', 'CONCAT', 'WORD_IMAGE_CLICK', 'POW']
  const unknown = allowedTypes.find((type) => !knownTypes.includes(type))
  if (unknown) fail(`allowedTypes 包含未知类型: ${unknown}`)
  if (!allowedTypes.includes(payload.defaultType)) fail('defaultType 不在 allowedTypes 内')

  const quotas = payload.quotas
  const quotaEntries: Array<[string, number]> = [
    ['challengePerMinute', quotas?.challengePerMinute ?? 0],
    ['verifyPerMinute', quotas?.verifyPerMinute ?? 0],
    ['challengePerDay', quotas?.challengePerDay ?? 0],
  ]
  for (const [name, value] of quotaEntries) {
    if (!Number.isInteger(value) || value <= 0 || value > APP_QUOTA_MAX) {
      fail(`${name} 必须在 1~${APP_QUOTA_MAX} 之间`)
    }
  }

  for (const cidr of payload.allowedIps ?? []) {
    if (!isValidIpOrCidr(cidr)) fail(`allowedIps 包含非法 CIDR: ${cidr}`)
  }
  if (
    !Number.isInteger(payload.ticketTtlSeconds) ||
    payload.ticketTtlSeconds < TICKET_TTL_MIN ||
    payload.ticketTtlSeconds > TICKET_TTL_MAX
  ) {
    fail(`ticketTtlSeconds 必须在 ${TICKET_TTL_MIN}~${TICKET_TTL_MAX} 之间`)
  }
}

function base64Url(bytes: Uint8Array): string {
  let binary = ''
  for (const byte of bytes) binary += String.fromCharCode(byte)
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/g, '')
}

function generateSecret(): string {
  const bytes = new Uint8Array(32)
  crypto.getRandomValues(bytes)
  // 32 字节随机数 → base64url 43 字符，与契约一致
  return base64Url(bytes)
}

function parseDateOnly(value: string): Date | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return null
  const [year, month, day] = value.split('-').map(Number)
  const date = new Date(year, month - 1, day)
  if (date.getFullYear() !== year || date.getMonth() !== month - 1 || date.getDate() !== day) {
    return null
  }
  return date
}

function formatDateOnly(date: Date): string {
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

function hashString(value: string): number {
  let hash = 2166136261
  for (let i = 0; i < value.length; i += 1) {
    hash ^= value.charCodeAt(i)
    hash = Math.imul(hash, 16777619)
  }
  return hash >>> 0
}

function buildUsage(appId: string, from: string, to: string): UsageItem[] {
  const fromDate = parseDateOnly(from)
  const toDate = parseDateOnly(to)
  if (!fromDate || !toDate) {
    throw new AdminApiError({
      code: AdminErrorCode.BAD_REQUEST,
      httpStatus: 400,
      serverMessage: 'from/to 必须为 YYYY-MM-DD',
    })
  }
  if (fromDate.getTime() > toDate.getTime()) {
    throw new AdminApiError({
      code: AdminErrorCode.BAD_REQUEST,
      httpStatus: 400,
      serverMessage: 'from 不能晚于 to',
    })
  }
  const spanDays = Math.round((toDate.getTime() - fromDate.getTime()) / 86_400_000) + 1
  if (spanDays > 31) {
    throw new AdminApiError({
      code: AdminErrorCode.BAD_REQUEST,
      httpStatus: 400,
      serverMessage: '日期跨度不能超过 31 天',
    })
  }

  const items: UsageItem[] = []
  const cursor = new Date(fromDate)
  for (let i = 0; i < spanDays; i += 1) {
    const date = formatDateOnly(cursor)
    const seed = hashString(`${appId}:${date}`)
    const isIdle = seed % 19 === 0
    const challenge = isIdle ? 0 : 620 + (seed % 3200)
    const verify = isIdle ? 0 : Math.round(challenge * (0.62 + ((seed >>> 8) % 28) / 100))
    items.push({ date, challenge, verify })
    cursor.setDate(cursor.getDate() + 1)
  }
  return items
}

/* ------------------------------ 用户 / 套餐 / 审计 mock ------------------------------ */

function normalizePage(value: number | undefined): number {
  const page = Number(value)
  return Number.isInteger(page) && page > 0 ? page : 1
}

function normalizeSize(value: number | undefined): number {
  const size = Number(value)
  if (!Number.isInteger(size) || size <= 0) return 20
  return Math.min(100, size)
}

function paginate<T>(items: T[], page: number, size: number): PageResult<T> {
  return {
    items: items.slice((page - 1) * size, page * size),
    page,
    size,
    total: items.length,
  }
}

function findUser(id: number): AdminUser {
  const user = state.users.find((item) => item.id === id)
  if (!user) {
    throw new AdminApiError({
      code: AdminErrorCode.BAD_REQUEST,
      httpStatus: 400,
      serverMessage: `用户不存在：${id}`,
    })
  }
  return user
}

function findPlan(code: string): Plan {
  const plan = state.plans.find((item) => item.code === code)
  if (!plan) {
    throw new AdminApiError({
      code: AdminErrorCode.BAD_REQUEST,
      httpStatus: 400,
      serverMessage: `套餐不存在：${code}`,
    })
  }
  return plan
}

/** 读取套餐视图：userCount / appCount 由当前 mock 数据实时计算 */
function planView(plan: Plan): Plan {
  return {
    ...plan,
    allowedTypes: [...plan.allowedTypes],
    quotas: { ...plan.quotas },
    userCount: state.users.filter((user) => user.planCode === plan.code).length,
    appCount: state.apps.filter((app) => app.planCode === plan.code).length,
  }
}

/** 读取用户视图：planName / appCount 由当前 mock 数据实时计算 */
function userView(user: AdminUser): AdminUser {
  const plan = state.plans.find((item) => item.code === user.planCode)
  return {
    ...user,
    planName: plan?.name ?? user.planCode,
    appCount: state.apps.filter((app) => app.ownerUserId === user.id).length,
  }
}

function pushAudit(
  action: string,
  target: string | null,
  email: string | null = null,
  actor: 'USER' | 'ADMIN' = 'ADMIN',
  detail: string | null = null,
): void {
  state.audit.unshift({
    id: state.nextAuditId,
    email,
    actor,
    action,
    actionLabel: AUDIT_ACTION_LABELS[action] ?? action,
    target,
    ip: '127.0.0.1',
    detail,
    createdAt: nowIso(),
  })
  state.nextAuditId += 1
}

function seedAudit(): AuditItem[] {
  const now = Date.now()
  const actionPool = [
    'USER_LOGIN',
    'USER_LOGIN',
    'USER_REGISTER',
    'APP_CREATE',
    'APP_UPDATE',
    'APP_SECRET_ROTATE',
    'APP_ENABLE',
    'APP_DISABLE',
    'RESOURCE_UPLOAD',
    'RESOURCE_BATCH_UPLOAD',
    'USER_PLAN_CHANGE',
    'PLAN_UPDATE',
    'ADMIN_APP_CREATE',
    'ADMIN_APP_DELETE',
    'USER_PASSWORD_CHANGE',
    'USER_LOGOUT',
    'USER_LOGIN_FAILED',
  ]
  const items: AuditItem[] = []
  for (let index = 0; index < 56; index += 1) {
    const seed = hashString(`audit:${index}`)
    const user = state.users[seed % state.users.length]
    const action = actionPool[seed % actionPool.length]
    const app = state.apps[(seed >>> 3) % state.apps.length]
    const isAdminAction = action.startsWith('ADMIN_')
    const actor = isAdminAction ? 'ADMIN' : 'USER'
    const target =
      action.includes('APP') || action.includes('SECRET') ? app.appId : null
    const detail =
      action === 'USER_PLAN_CHANGE'
        ? `套餐切换为 ${user.planCode}`
        : action === 'PLAN_UPDATE'
          ? '已同步 2 个应用配置'
          : action === 'USER_LOGIN_FAILED'
            ? '密码错误'
            : null
    items.push({
      id: 1000 + index,
      email: isAdminAction ? null : user.email,
      actor,
      action,
      actionLabel: AUDIT_ACTION_LABELS[action] ?? action,
      target,
      ip: `203.0.113.${10 + (seed % 60)}`,
      detail,
      createdAt: new Date(now - index * 7.5 * 3_600_000 - (seed % 50) * 60_000).toISOString(),
    })
  }
  return items
}

/** 校验套餐可写字段（与 §5.3 约束一致） */
function assertPlanPayload(payload: PlanPayload): void {
  const fail = (message: string): never => {
    throw new AdminApiError({
      code: AdminErrorCode.BAD_REQUEST,
      httpStatus: 400,
      serverMessage: message,
    })
  }
  const name = payload.name?.trim() ?? ''
  if (!name) fail('套餐名称不能为空')
  if (name.length > 64) fail('套餐名称不能超过 64 个字符')
  if (payload.description && payload.description.length > 255) {
    fail('套餐描述不能超过 255 个字符')
  }
  if (
    !Number.isInteger(payload.maxApps) ||
    payload.maxApps < PLAN_MAX_APPS_MIN ||
    payload.maxApps > PLAN_MAX_APPS_MAX
  ) {
    fail(`maxApps 必须在 ${PLAN_MAX_APPS_MIN}~${PLAN_MAX_APPS_MAX} 之间`)
  }
  const allowedTypes = Array.isArray(payload.allowedTypes) ? payload.allowedTypes : []
  if (allowedTypes.length === 0) fail('allowedTypes 不能为空')
  const knownTypes = ['SLIDER', 'ROTATE', 'CONCAT', 'WORD_IMAGE_CLICK', 'POW']
  const unknown = allowedTypes.find((type) => !knownTypes.includes(type))
  if (unknown) fail(`allowedTypes 包含未知类型: ${unknown}`)

  const quotas = payload.quotas
  const quotaEntries: Array<[string, number]> = [
    ['challengePerMinute', quotas?.challengePerMinute ?? 0],
    ['verifyPerMinute', quotas?.verifyPerMinute ?? 0],
    ['challengePerDay', quotas?.challengePerDay ?? 0],
  ]
  for (const [quotaName, value] of quotaEntries) {
    if (!Number.isInteger(value) || value <= 0 || value > APP_QUOTA_MAX) {
      fail(`${quotaName} 必须在 1~${APP_QUOTA_MAX} 之间`)
    }
  }
  if (
    !Number.isInteger(payload.ticketTtlSeconds) ||
    payload.ticketTtlSeconds < TICKET_TTL_MIN ||
    payload.ticketTtlSeconds > TICKET_TTL_MAX
  ) {
    fail(`ticketTtlSeconds 必须在 ${TICKET_TTL_MIN}~${TICKET_TTL_MAX} 之间`)
  }
  if (!Number.isInteger(payload.sortOrder) || payload.sortOrder < 0 || payload.sortOrder > 1_000_000) {
    fail('sortOrder 必须为 0~1000000 的整数')
  }
}

/** 把套餐配置同步到指定门户应用，返回同步数量 */
function applyPlanToPortalApps(plan: Plan, predicate: (app: AdminApp) => boolean): number {
  let count = 0
  for (const app of state.apps) {
    if (app.source !== 'PORTAL' || !predicate(app)) continue
    app.planCode = plan.code
    app.allowedTypes = [...plan.allowedTypes]
    app.defaultType = plan.allowedTypes.includes(app.defaultType)
      ? app.defaultType
      : (plan.allowedTypes[0] ?? app.defaultType)
    app.quotas = { ...plan.quotas }
    app.ticketTtlSeconds = plan.ticketTtlSeconds
    count += 1
  }
  return count
}

/* ------------------------------ 资源管理 mock ------------------------------ */

function svgBlob(text: string, width: number, height: number, background: string): Blob {
  const svg = [
    `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}" viewBox="0 0 ${width} ${height}">`,
    `<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1">`,
    `<stop offset="0%" stop-color="${background}"/><stop offset="100%" stop-color="#0F172A"/>`,
    `</linearGradient></defs>`,
    `<rect width="100%" height="100%" fill="url(#g)"/>`,
    `<circle cx="${width * 0.78}" cy="${height * 0.28}" r="${height * 0.16}" fill="#22C55E" opacity="0.9"/>`,
    `<text x="${width / 2}" y="${height / 2}" fill="#F8FAFC" font-size="${Math.round(height / 7)}" font-family="sans-serif" text-anchor="middle">${text}</text>`,
    `</svg>`,
  ].join('')
  return new Blob([svg], { type: 'image/svg+xml' })
}

function svgDataUrl(text: string, width: number, height: number, background: string): string {
  const svg = [
    `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}">`,
    `<rect width="100%" height="100%" fill="${background}"/>`,
    `<text x="50%" y="54%" fill="#0F172A" font-size="${Math.round(height / 7)}" font-family="sans-serif" text-anchor="middle">${text}</text>`,
    `</svg>`,
  ].join('')
  return `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`
}

function seedResources(): ResourceItem[] {
  const now = Date.now()
  const day = 86_400_000
  const seeds: Array<{
    id: number
    captchaType: string
    storageType: ResourceItem['storageType']
    name: string
    tag: string
    enabled: boolean
    createdOffsetDays: number
    width: number
    height: number
    color: string
    publicUrl?: string
  }> = [
    {
      id: 1,
      captchaType: 'SLIDER',
      storageType: 'CLASSPATH',
      name: 'builtin-slider-blue.svg',
      tag: 'default',
      enabled: true,
      createdOffsetDays: 6,
      width: 600,
      height: 360,
      color: '#1D4ED8',
    },
    {
      id: 2,
      captchaType: 'SLIDER',
      storageType: 'LOCAL',
      name: 'shop-background-01.svg',
      tag: 'shop',
      enabled: true,
      createdOffsetDays: 3,
      width: 600,
      height: 360,
      color: '#15803D',
    },
    {
      id: 3,
      captchaType: 'ROTATE',
      storageType: 'LOCAL',
      name: 'rotate-fallback.svg',
      tag: 'default',
      enabled: false,
      createdOffsetDays: 2,
      width: 480,
      height: 480,
      color: '#B45309',
    },
    {
      id: 4,
      captchaType: 'CONCAT',
      storageType: 'OSS',
      name: 'upyun-concat-01.svg',
      tag: 'cdn',
      enabled: true,
      createdOffsetDays: 1,
      width: 600,
      height: 360,
      color: '#7C3AED',
      publicUrl: svgDataUrl('OSS · CONCAT', 600, 360, '#EDE9FE'),
    },
    {
      id: 5,
      captchaType: 'ALL',
      storageType: 'CLASSPATH',
      name: 'builtin-generic-01.svg',
      tag: 'default',
      enabled: true,
      createdOffsetDays: 5,
      width: 600,
      height: 360,
      color: '#0F766E',
    },
    {
      id: 6,
      captchaType: 'ALL',
      storageType: 'LOCAL',
      name: 'generic-banner-01.svg',
      tag: 'generic',
      enabled: true,
      createdOffsetDays: 2,
      width: 600,
      height: 360,
      color: '#0891B2',
    },
  ]

  return seeds.map((seed) => {
    const blob = svgBlob(`${seed.captchaType} · ${seed.tag}`, seed.width, seed.height, seed.color)
    if (seed.storageType !== 'OSS') {
      resourceBlobs.set(seed.id, blob)
    }
    return {
      id: seed.id,
      captchaType: seed.captchaType,
      storageType: seed.storageType,
      originalName: seed.name,
      contentType: 'image/svg+xml',
      sizeBytes: seed.storageType === 'OSS' ? 2048 : blob.size,
      width: seed.width,
      height: seed.height,
      tag: seed.tag,
      enabled: seed.enabled,
      publicUrl: seed.publicUrl ?? null,
      createdAt: new Date(now - seed.createdOffsetDays * day).toISOString(),
    }
  })
}

state.resources = seedResources()
state.nextResourceId = state.resources.length + 1
state.audit = seedAudit()
state.nextAuditId = state.audit.reduce((max, item) => Math.max(max, item.id), 999) + 1

function findResource(id: number): ResourceItem {
  const resource = state.resources.find((item) => item.id === id)
  if (!resource) {
    throw new AdminApiError({
      code: AdminErrorCode.BAD_REQUEST,
      httpStatus: 400,
      serverMessage: `资源不存在: ${id}`,
    })
  }
  return resource
}

async function readImageSize(blob: Blob): Promise<{ width: number | null; height: number | null }> {
  if (typeof createImageBitmap !== 'function') return { width: null, height: null }
  try {
    const bitmap = await createImageBitmap(blob)
    const size = { width: bitmap.width, height: bitmap.height }
    bitmap.close()
    return size
  } catch {
    return { width: null, height: null }
  }
}

/** 单文件校验（批量上传逐文件失败原因）；通过返回 null */
function validateImageFile(file: File): BatchUploadError | null {
  if (!file || file.size === 0) return { code: 403, msg: '文件为空，请重新选择' }
  if (file.size > RESOURCE_MAX_UPLOAD_BYTES) {
    return { code: 403, msg: '单张图片超过 5MB 上限' }
  }
  const allowed = ['image/jpeg', 'image/png']
  const typeOk = allowed.includes(file.type)
  const extOk = /\.(jpe?g|png)$/i.test(file.name)
  if ((file.type && !typeOk) || (!file.type && !extOk)) {
    return { code: 403, msg: '仅支持 JPG / PNG 格式' }
  }
  return null
}

/** 写入一条本地资源记录（单张上传与批量上传共用） */
async function createLocalResource(file: File, captchaType: string, tag: string): Promise<ResourceItem> {
  const size = await readImageSize(file)
  const id = state.nextResourceId
  state.nextResourceId += 1
  const created: ResourceItem = {
    id,
    captchaType,
    storageType: 'LOCAL',
    originalName: file.name,
    contentType: file.type || 'image/png',
    sizeBytes: file.size,
    width: size.width,
    height: size.height,
    tag: tag.trim() || 'default',
    enabled: true,
    publicUrl: null,
    createdAt: nowIso(),
  }
  resourceBlobs.set(id, file)
  state.resources.unshift(created)
  return { ...created }
}

function assertResourceCaptchaType(captchaType: string): string {
  const type = captchaType.trim().toUpperCase()
  if (!(RESOURCE_CAPTCHA_TYPES as readonly string[]).includes(type)) {
    throw new AdminApiError({
      code: AdminErrorCode.BAD_REQUEST,
      httpStatus: 400,
      serverMessage: `不支持的验证码类型: ${captchaType}`,
    })
  }
  return type
}

export const mockApi = {
  async login(username: string, password: string): Promise<AdminLoginResult> {
    await randomLatency()
    if (!username.trim() || password.length < 6 || password === 'invalid') {
      throw new AdminApiError({
        code: AdminErrorCode.UNAUTHORIZED,
        httpStatus: 401,
        serverMessage: '用户名或密码错误',
      })
    }
    mockLoggedInUser = username.trim()
    return {
      token: `mock-session-${Date.now().toString(36)}`,
      username: mockLoggedInUser,
      expiresAt: new Date(Date.now() + 12 * 60 * 60 * 1000).toISOString(),
      sessionTtlSeconds: 12 * 60 * 60,
    }
  },

  async logout(): Promise<boolean> {
    await randomLatency()
    mockLoggedInUser = ''
    return true
  },

  async session(): Promise<AdminSessionInfo> {
    await randomLatency()
    return {
      username: mockLoggedInUser || 'admin',
      expiresAt: new Date(Date.now() + 12 * 60 * 60 * 1000).toISOString(),
    }
  },

  async overview(token?: string): Promise<OverviewData> {
    assertMockToken(token)
    await randomLatency()
    const enabledAppCount = state.apps.filter((app) => app.enabled).length
    return {
      version: MOCK_VERSION,
      startedAt: new Date(startedAtMs).toISOString(),
      uptimeSeconds: Math.max(1, Math.floor((Date.now() - startedAtMs) / 1000)),
      serverTime: nowIso(),
      appCount: state.apps.length,
      enabledAppCount,
      redis: 'UP',
    }
  },

  async listApps(): Promise<AdminApp[]> {
    await randomLatency()
    return state.apps.map((app) => cloneApp(app))
  },

  async getApp(appId: string): Promise<AdminApp> {
    await randomLatency()
    return cloneApp(findApp(appId))
  },

  async createApp(payload: CreateAppPayload): Promise<CreateAppResult> {
    await randomLatency()
    const appId = payload.appId.trim()
    if (!APP_ID_PATTERN.test(appId)) {
      throw new AdminApiError({
        code: AdminErrorCode.BAD_REQUEST,
        httpStatus: 400,
        serverMessage: `appId 格式非法（需匹配 ^[a-z0-9][a-z0-9_-]{2,31}$）: ${appId}`,
      })
    }
    if (state.apps.some((item) => item.appId === appId)) {
      throw new AdminApiError({
        code: AdminErrorCode.BAD_REQUEST,
        httpStatus: 400,
        serverMessage: `应用已存在: ${appId}`,
      })
    }
    assertAppPayload(payload)
    const secret = generateSecret()
    const app: AdminApp = {
      appId,
      name: appId,
      ownerUserId: null,
      ownerEmail: null,
      planCode: null,
      source: 'ADMIN',
      enabled: payload.enabled,
      allowedTypes: [...payload.allowedTypes],
      defaultType: payload.defaultType,
      quotas: { ...payload.quotas },
      allowedIps: [...payload.allowedIps],
      ticketTtlSeconds: payload.ticketTtlSeconds,
      secretConfigured: true,
      previousSecretActiveUntil: null,
    }
    state.apps.push(app)
    pushAudit('ADMIN_APP_CREATE', appId)
    return { app: cloneApp(app), secret }
  },

  async updateApp(appId: string, payload: AppPayload): Promise<AdminApp> {
    await randomLatency()
    const app = findApp(appId)
    assertAppPayload(payload)
    app.enabled = payload.enabled
    app.allowedTypes = [...payload.allowedTypes]
    app.defaultType = payload.defaultType
    app.quotas = { ...payload.quotas }
    app.allowedIps = [...payload.allowedIps]
    app.ticketTtlSeconds = payload.ticketTtlSeconds
    pushAudit('ADMIN_APP_UPDATE', appId)
    return cloneApp(app)
  },

  async deleteApp(appId: string): Promise<boolean> {
    await randomLatency()
    findApp(appId)
    state.apps = state.apps.filter((item) => item.appId !== appId)
    pushAudit('ADMIN_APP_DELETE', appId)
    return true
  },

  async setEnabled(appId: string, enabled: boolean): Promise<AppToggleResult> {
    await randomLatency()
    const app = findApp(appId)
    if (!APP_ID_PATTERN.test(appId)) {
      throw new AdminApiError({ code: AdminErrorCode.BAD_REQUEST, httpStatus: 400 })
    }
    app.enabled = enabled
    pushAudit(enabled ? 'ADMIN_APP_ENABLE' : 'ADMIN_APP_DISABLE', appId)
    return { appId, enabled, persisted: true }
  },

  async rotateSecret(appId: string): Promise<RotateSecretResult> {
    await randomLatency()
    const app = findApp(appId)
    const secret = generateSecret()
    const createdAt = nowIso()
    const expiresAt = new Date(Date.now() + 7 * 86_400_000).toISOString()
    app.secretConfigured = true
    app.previousSecretActiveUntil = expiresAt
    pushAudit('ADMIN_APP_SECRET_ROTATE', appId)
    return {
      appId,
      secret,
      secretType: 'current',
      createdAt,
      previousSecretExpiresAt: expiresAt,
    }
  },

  async usage(appId: string, from: string, to: string): Promise<UsageResult> {
    await randomLatency()
    findApp(appId)
    return { appId, items: buildUsage(appId, from, to) }
  },

  async reload(): Promise<ReloadResult> {
    await sleep(260)
    state.reloadCount += 1
    return { appCount: state.apps.length, reloadedAt: nowIso() }
  },

  async listResources(captchaType?: string): Promise<ResourceItem[]> {
    await randomLatency()
    const type = captchaType?.trim().toUpperCase()
    return state.resources
      .filter((item) => !type || item.captchaType === type)
      .map((item) => ({ ...item }))
  },

  async uploadResource(input: ResourceUploadInput): Promise<ResourceItem> {
    await randomLatency()
    const type = assertResourceCaptchaType(input.captchaType)
    if (input.storageType === 'OSS') {
      throw new AdminApiError({
        code: AdminErrorCode.BAD_REQUEST,
        httpStatus: 400,
        serverMessage: 'OSS 未启用或配置不完整，无法上传',
      })
    }
    const error = validateImageFile(input.file)
    if (error) {
      throw new AdminApiError({
        code: AdminErrorCode.BAD_REQUEST,
        httpStatus: 400,
        serverMessage: error.msg,
      })
    }
    const created = await createLocalResource(input.file, type, input.tag)
    pushAudit('RESOURCE_UPLOAD', created.originalName ?? `#${created.id}`)
    return created
  },

  /**
   * POST /resources/batch（mock）：
   * - 与真实服务端一致，一次请求提交全部文件，逐文件返回结果；
   * - 通过 onProgress 模拟整批上传字节进度，便于演示进度条。
   */
  async uploadResourcesBatch(
    input: BatchUploadInput,
    onProgress?: (progress: UploadProgress) => void,
  ): Promise<BatchUploadResult> {
    const files = input.files ?? []
    const fail = (message: string): never => {
      throw new AdminApiError({
        code: AdminErrorCode.BAD_REQUEST,
        httpStatus: 400,
        serverMessage: message,
      })
    }
    const type = assertResourceCaptchaType(input.captchaType)
    if (files.length === 0) fail('files 不能为空')
    if (files.length > RESOURCE_BATCH_MAX_FILES) fail(`单批最多 ${RESOURCE_BATCH_MAX_FILES} 张图片`)
    const totalBytes = files.reduce((sum, file) => sum + file.size, 0)
    if (totalBytes > RESOURCE_BATCH_MAX_TOTAL_BYTES) fail('整批总大小超过 50MB')

    // 模拟上传阶段进度（分 8 步推进到 100%，随后进入服务端处理）
    const steps = 8
    for (let step = 1; step <= steps; step += 1) {
      await sleep(55)
      onProgress?.({
        loaded: Math.round((totalBytes * step) / steps),
        total: totalBytes,
        percent: Math.round((step / steps) * 100),
      })
    }
    await randomLatency()

    const results: BatchUploadResultItem[] = []
    const ossUnavailable = input.storageType === 'OSS'
    for (const file of files) {
      const validation = validateImageFile(file)
      if (ossUnavailable) {
        results.push({
          fileName: file.name,
          success: false,
          resource: null,
          error: { code: 403, msg: 'OSS 未启用或配置不完整，无法上传' },
        })
        continue
      }
      if (validation) {
        results.push({ fileName: file.name, success: false, resource: null, error: validation })
        continue
      }
      const created = await createLocalResource(file, type, input.tag)
      results.push({ fileName: file.name, success: true, resource: created, error: null })
    }

    const successCount = results.filter((item) => item.success).length
    const failureCount = results.length - successCount
    if (successCount > 0) {
      pushAudit('RESOURCE_BATCH_UPLOAD', `${successCount} 张`)
    }
    return { successCount, failureCount, results }
  },

  async setResourceEnabled(id: number, enabled: boolean): Promise<ResourceItem> {
    await randomLatency()
    const resource = findResource(id)
    resource.enabled = enabled
    pushAudit(
      enabled ? 'RESOURCE_ENABLE' : 'RESOURCE_DISABLE',
      resource.originalName ?? `#${resource.id}`,
    )
    return { ...resource }
  },

  async deleteResource(id: number): Promise<boolean> {
    await randomLatency()
    const resource = findResource(id)
    state.resources = state.resources.filter((item) => item.id !== id)
    resourceBlobs.delete(id)
    pushAudit('RESOURCE_DELETE', resource.originalName ?? `#${id}`)
    return true
  },

  async resourceContent(id: number): Promise<Blob> {
    await sleep(120)
    const resource = findResource(id)
    if (resource.storageType === 'OSS') {
      throw new AdminApiError({
        code: AdminErrorCode.BAD_REQUEST,
        httpStatus: 400,
        serverMessage: 'OSS 资源请使用公网地址预览',
      })
    }
    const blob = resourceBlobs.get(id)
    if (!blob) {
      throw new AdminApiError({
        code: AdminErrorCode.INTERNAL,
        httpStatus: 500,
        serverMessage: '读取资源内容失败',
      })
    }
    return blob
  },

  async getResourceSettings(): Promise<ResourceSettings> {
    await randomLatency()
    return { ...state.resourceSettings }
  },

  async updateResourceSettings(settings: ResourceSettings): Promise<ResourceSettings> {
    await randomLatency()
    const suffix = (settings.ossThumbnailSuffix ?? '').trim()
    const message = validateOssThumbnailSuffix(suffix)
    if (message) {
      throw new AdminApiError({
        code: AdminErrorCode.BAD_REQUEST,
        httpStatus: 400,
        serverMessage: message,
      })
    }
    state.resourceSettings = { ossThumbnailSuffix: suffix }
    pushAudit('RESOURCE_SETTINGS_UPDATE', suffix || '原图')
    return { ...state.resourceSettings }
  },

  /* ------------------------------ 客户用户 ------------------------------ */

  async listUsers(query: UserListQuery): Promise<PageResult<AdminUser>> {
    await randomLatency()
    const page = normalizePage(query.page)
    const size = normalizeSize(query.size)
    const keyword = query.keyword?.trim().toLowerCase() ?? ''
    const planCode = query.planCode?.trim().toUpperCase() ?? ''
    const status = query.status ?? ''
    const filtered = state.users.filter((user) => {
      if (keyword && !user.email.toLowerCase().includes(keyword) && !user.nickname.toLowerCase().includes(keyword)) {
        return false
      }
      if (planCode && user.planCode !== planCode) return false
      if (status && user.status !== status) return false
      return true
    })
    return paginate(filtered.map((user) => userView(user)), page, size)
  },

  async getUser(id: number): Promise<UserDetailResult> {
    await randomLatency()
    const user = findUser(id)
    const apps: UserAppItem[] = state.apps
      .filter((app) => app.ownerUserId === id)
      .map((app, index) => ({
        appId: app.appId,
        name: app.name,
        enabled: app.enabled,
        planCode: app.planCode,
        createdAt: daysAgoIso(20 - index * 3, 10, 0),
      }))
    return { user: userView(user), apps }
  },

  async setUserEnabled(id: number, enabled: boolean): Promise<AdminUser> {
    await randomLatency()
    const user = findUser(id)
    user.status = enabled ? 'ACTIVE' : 'DISABLED'
    pushAudit(enabled ? 'USER_ENABLE' : 'USER_DISABLE', null, user.email)
    return userView(user)
  },

  async updateUserPlan(id: number, planCode: string): Promise<UserPlanResult> {
    await randomLatency()
    const user = findUser(id)
    const plan = findPlan(planCode.trim().toUpperCase())
    user.planCode = plan.code
    user.planName = plan.name
    const syncedApps = applyPlanToPortalApps(plan, (app) => app.ownerUserId === user.id)
    pushAudit('USER_PLAN_CHANGE', null, user.email, 'ADMIN', `套餐切换为 ${plan.code}，同步 ${syncedApps} 个应用`)
    return { user: userView(user), syncedApps }
  },

  /* ------------------------------ 套餐管理 ------------------------------ */

  async listPlans(): Promise<Plan[]> {
    await randomLatency()
    return state.plans
      .map((plan) => planView(plan))
      .sort((left, right) => left.sortOrder - right.sortOrder || left.code.localeCompare(right.code))
  },

  async createPlan(payload: CreatePlanPayload): Promise<Plan> {
    await randomLatency()
    const code = payload.code?.trim().toUpperCase() ?? ''
    if (!PLAN_CODE_PATTERN.test(code)) {
      throw new AdminApiError({
        code: AdminErrorCode.BAD_REQUEST,
        httpStatus: 400,
        serverMessage: '套餐编码需匹配 ^[A-Z][A-Z0-9_]{2,31}$（大写字母开头，3~32 位）',
      })
    }
    if (state.plans.some((plan) => plan.code === code)) {
      throw new AdminApiError({
        code: AdminErrorCode.BAD_REQUEST,
        httpStatus: 400,
        serverMessage: `套餐编码已存在：${code}`,
      })
    }
    assertPlanPayload(payload)
    const plan: Plan = {
      code,
      name: payload.name.trim(),
      description: payload.description?.trim() ? payload.description.trim() : null,
      maxApps: payload.maxApps,
      allowedTypes: [...payload.allowedTypes],
      quotas: { ...payload.quotas },
      ticketTtlSeconds: payload.ticketTtlSeconds,
      enabled: payload.enabled,
      sortOrder: payload.sortOrder,
      userCount: 0,
      appCount: 0,
      builtin: false,
    }
    state.plans.push(plan)
    state.nextPlanSortOrder = Math.max(state.nextPlanSortOrder, plan.sortOrder + 10)
    pushAudit('PLAN_CREATE', code)
    return planView(plan)
  },

  async updatePlan(code: string, payload: PlanPayload): Promise<PlanUpdateResult> {
    await randomLatency()
    const plan = findPlan(code.trim().toUpperCase())
    assertPlanPayload(payload)
    plan.name = payload.name.trim()
    plan.description = payload.description?.trim() ? payload.description.trim() : null
    plan.maxApps = payload.maxApps
    plan.allowedTypes = [...payload.allowedTypes]
    plan.quotas = { ...payload.quotas }
    plan.ticketTtlSeconds = payload.ticketTtlSeconds
    plan.enabled = payload.enabled
    plan.sortOrder = payload.sortOrder
    const syncedApps = applyPlanToPortalApps(plan, (app) => app.planCode === plan.code)
    pushAudit('PLAN_UPDATE', plan.code, null, 'ADMIN', `同步 ${syncedApps} 个应用`)
    return { plan: planView(plan), syncedApps }
  },

  async deletePlan(code: string): Promise<boolean> {
    await randomLatency()
    const plan = findPlan(code.trim().toUpperCase())
    const fail = (message: string): never => {
      throw new AdminApiError({
        code: AdminErrorCode.BAD_REQUEST,
        httpStatus: 400,
        serverMessage: message,
      })
    }
    if (plan.builtin) fail('内置套餐不允许删除')
    const view = planView(plan)
    if (view.userCount > 0) fail(`该套餐仍有 ${view.userCount} 个用户，无法删除`)
    if (view.appCount > 0) fail(`该套餐仍有 ${view.appCount} 个应用，无法删除`)
    state.plans = state.plans.filter((item) => item.code !== plan.code)
    pushAudit('PLAN_DELETE', plan.code)
    return true
  },

  async setPlanEnabled(code: string, enabled: boolean): Promise<Plan> {
    await randomLatency()
    const plan = findPlan(code.trim().toUpperCase())
    if (!enabled && plan.code === BUILTIN_TRIAL_PLAN_CODE) {
      throw new AdminApiError({
        code: AdminErrorCode.BAD_REQUEST,
        httpStatus: 400,
        serverMessage: '内置体验版（TRIAL）不允许停用',
      })
    }
    plan.enabled = enabled
    pushAudit(enabled ? 'PLAN_ENABLE' : 'PLAN_DISABLE', plan.code)
    return planView(plan)
  },

  /* ------------------------------ 操作审计 ------------------------------ */

  async listAudit(query: AuditListQuery): Promise<PageResult<AuditItem>> {
    await randomLatency()
    const page = normalizePage(query.page)
    const size = normalizeSize(query.size)
    const action = query.action?.trim() ?? ''
    const keyword = query.keyword?.trim().toLowerCase() ?? ''
    const from = query.from?.trim() ?? ''
    const to = query.to?.trim() ?? ''
    const fail = (message: string): never => {
      throw new AdminApiError({
        code: AdminErrorCode.BAD_REQUEST,
        httpStatus: 400,
        serverMessage: message,
      })
    }
    const fromDate = from ? parseDateOnly(from) : null
    const toDate = to ? parseDateOnly(to) : null
    if (from && !fromDate) fail('from 必须为 YYYY-MM-DD')
    if (to && !toDate) fail('to 必须为 YYYY-MM-DD')
    if (fromDate && toDate && fromDate.getTime() > toDate.getTime()) fail('from 不能晚于 to')
    if (fromDate && toDate) {
      const span = Math.round((toDate.getTime() - fromDate.getTime()) / 86_400_000) + 1
      if (span > 90) fail('日期跨度不能超过 90 天')
    }

    const filtered = state.audit
      .filter((item) => {
        if (action && item.action !== action) return false
        if (keyword) {
          const email = item.email?.toLowerCase() ?? ''
          const target = item.target?.toLowerCase() ?? ''
          if (!email.includes(keyword) && !target.includes(keyword)) return false
        }
        const date = formatDateOnly(new Date(item.createdAt))
        if (from && date < from) return false
        if (to && date > to) return false
        return true
      })
      .sort((left, right) => right.createdAt.localeCompare(left.createdAt))

    return paginate(filtered.map((item) => ({ ...item })), page, size)
  },
}
