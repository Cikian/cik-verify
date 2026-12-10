/**
 * 门户接口数据类型。
 *
 * 唯一来源：docs/接口文档/用户端接口文档-v1.md。
 * 字段名与契约为准，前端不做改名；可选字段用 `?` 标注契约中的可缺省项。
 */

/** 统一响应信封 */
export interface ApiEnvelope<T> {
  code: number
  msg: string
  data: T
}

/** 套餐配额（契约中的 quotas 对象） */
export interface PlanQuotas {
  challengePerMinute: number
  verifyPerMinute: number
  challengePerDay: number
}

/** 套餐摘要（用户对象内嵌） */
export interface PlanSummary {
  code: string
  name: string
  description?: string
}

/** 完整套餐（/meta、/auth/me 的 user.plan） */
export interface Plan extends PlanSummary {
  description: string
  maxApps: number
  allowedTypes: string[]
  quotas: PlanQuotas
  /** 仅 /meta 返回；登录后按 current 标记当前套餐 */
  ticketTtlSeconds?: number
  current?: boolean
}

/** 验证码类型元数据 */
export interface CaptchaTypeMeta {
  type: string
  name: string
  description: string
}

/** GET /portal/v1/meta 的 service 段 */
export interface ServiceMeta {
  name: string
  version: string
  supportEmail: string
  docsPath: string
}

export interface MetaData {
  service: ServiceMeta
  captchaTypes: CaptchaTypeMeta[]
  plans: Plan[]
}

/** 门户用户 */
export interface PortalUser {
  id: number
  email: string
  nickname: string
  plan: Plan
  createdAt: string
  lastLoginAt?: string
  emailVerified?: boolean
}

/** 登录/注册成功返回 */
export interface AuthData {
  user: PortalUser
  sessionExpiresAt: string
}

/** GET /portal/v1/auth/me 返回 */
export interface MeData {
  user: PortalUser
  appCount: number
  sessionExpiresAt: string
}

/** 应用今日用量 */
export interface AppUsageToday {
  challenge: number
  verify: number
}

/** 门户应用对象（永不包含 appSecret） */
export interface PortalApp {
  appId: string
  name: string
  enabled: boolean
  allowedTypes: string[]
  defaultType: string
  quotas: PlanQuotas
  ticketTtlSeconds: number
  planCode: string
  createdAt: string
  updatedAt: string
  usageToday: AppUsageToday
}

/** POST /portal/v1/apps 成功（secret 仅此一次） */
export interface CreateAppData {
  app: PortalApp
  secret: string
}

/** POST /portal/v1/apps/{appId}/rotate-secret 成功（secret 仅此一次） */
export interface RotateSecretData {
  appId: string
  secret: string
  secretType: string
  createdAt: string
  previousSecretExpiresAt: string
}

/** 单日用量 */
export interface UsageItem {
  date: string
  challenge: number
  verify: number
}

export interface UsageData {
  appId: string
  items: UsageItem[]
}

/** 安全/操作记录 */
export interface AuditItem {
  action: string
  actionLabel: string
  target: string
  ip: string
  createdAt: string
}

/** 发送邮箱验证码成功 */
export interface EmailCodeData {
  expiresInSeconds: number
  resendAfterSeconds: number
}

/** 发送邮箱验证码的用途 */
export type EmailCodePurpose = 'REGISTER' | 'RESET_PASSWORD'

/** 注册请求 */
export interface RegisterPayload {
  email: string
  code: string
  password: string
  nickname?: string
}

/** 登录请求 */
export interface LoginPayload {
  email: string
  password: string
  captchaTicket?: string
}

/** 找回密码请求 */
export interface ResetPasswordPayload {
  email: string
  code: string
  password: string
}

/** 修改密码请求 */
export interface ChangePasswordPayload {
  currentPassword: string
  newPassword: string
}

/** 验证码类型常量（与契约一致） */
export const CAPTCHA_TYPES = [
  'SLIDER',
  'ROTATE',
  'CONCAT',
  'WORD_IMAGE_CLICK',
  'POW',
] as const

export type CaptchaTypeName = (typeof CAPTCHA_TYPES)[number]

/** 类型中文名兜底（/meta 不可用时首页仍可展示能力区） */
export const CAPTCHA_TYPE_FALLBACK: CaptchaTypeMeta[] = [
  { type: 'SLIDER', name: '滑动拼图', description: '拖动滑块对齐拼图缺口' },
  { type: 'ROTATE', name: '旋转验证', description: '拖动滑块把图片转到正确角度' },
  { type: 'CONCAT', name: '滑动还原', description: '拖动滑块还原被打乱的图片' },
  { type: 'WORD_IMAGE_CLICK', name: '文字点选', description: '按顺序点击图片中的文字' },
  { type: 'POW', name: '工作量证明', description: '自动完成轻量计算验证' },
]

/** 类型 → 中文名 */
export function captchaTypeLabel(type: string): string {
  return CAPTCHA_TYPE_FALLBACK.find((item) => item.type === type)?.name ?? type
}
