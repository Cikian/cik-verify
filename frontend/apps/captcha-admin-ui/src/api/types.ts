/**
 * 管理面 API v1 数据契约（严格对应 docs/接口文档/管理接口文档-v1.md，不得擅自扩展字段语义）
 */

/** 统一响应包装：{ code, msg, data } */
export interface ApiEnvelope<T> {
  code: number
  msg: string
  data: T
}

/** POST /admin/v1/auth/login：用户名密码登录后一次性返回的会话 token */
export interface AdminLoginResult {
  token: string
  username: string
  expiresAt: string
  sessionTtlSeconds: number
}

/** GET /admin/v1/auth/me */
export interface AdminSessionInfo {
  username: string
  /** 静态 Token 兼容模式下为 null */
  expiresAt: string | null
}

/** GET /admin/v1/overview */
export interface OverviewData {
  version: string
  /** ISO-8601 带时区，例如 2026-10-19T00:00:00+08:00 */
  startedAt: string
  uptimeSeconds: number
  /** ISO-8601 带时区，服务端时间（用于展示与校准提示） */
  serverTime: string
  appCount: number
  enabledAppCount: number
  /** 约定为 UP / DOWN，保留字符串以兼容服务端扩展 */
  redis: string
}

/** 应用配额：每分钟挑战 / 每分钟验证 / 每日挑战 */
export interface AppQuotas {
  challengePerMinute: number
  verifyPerMinute: number
  challengePerDay: number
}

/** 应用来源：管理端直接创建 / 客户门户自助创建（管理接口文档 v1 §5.1） */
export type AppSource = 'ADMIN' | 'PORTAL'

export const APP_SOURCE_LABELS: Record<string, string> = {
  ADMIN: '管理端创建',
  PORTAL: '客户门户创建',
}

export function appSourceLabel(source: string): string {
  return APP_SOURCE_LABELS[source] ?? source
}

/** GET /admin/v1/apps 元素；不包含任何 secret 明文 */
export interface AdminApp {
  appId: string
  /** 应用名称（门户创建时用户填写；管理端创建时默认等于 appId） */
  name: string
  /** 归属用户 ID；null 表示管理端直接创建 */
  ownerUserId: number | null
  /** 归属用户邮箱；null 表示管理端直接创建 */
  ownerEmail: string | null
  /** 创建时使用的套餐编码；null 表示未绑定套餐 */
  planCode: string | null
  source: AppSource | string
  enabled: boolean
  allowedTypes: string[]
  defaultType: string
  quotas: AppQuotas
  allowedIps: string[]
  ticketTtlSeconds: number
  secretConfigured: boolean
  /** 上一把 secret 仍然有效的截止时间；null 表示没有处于过渡期的旧密钥 */
  previousSecretActiveUntil: string | null
}

/** POST /apps/{appId}/enable|disable */
export interface AppToggleResult {
  appId: string
  enabled: boolean
  /** 是否已持久化到服务端 MySQL */
  persisted: boolean
}

/** appId 规则：与服务端 AppRegistry.APP_ID_PATTERN 一致 */
export const APP_ID_PATTERN = /^[a-z0-9][a-z0-9_-]{2,31}$/

/** 配额上限（服务端校验 1~10_000_000） */
export const APP_QUOTA_MAX = 10_000_000

/** ticket TTL 允许范围（秒） */
export const TICKET_TTL_MIN = 30
export const TICKET_TTL_MAX = 3600

/** 创建/更新应用的可写字段（appId 只在创建时提交） */
export interface AppPayload {
  enabled: boolean
  allowedTypes: string[]
  defaultType: string
  quotas: AppQuotas
  allowedIps: string[]
  ticketTtlSeconds: number
}

/** POST /apps 请求体 */
export interface CreateAppPayload extends AppPayload {
  appId: string
}

/** POST /apps 响应：应用 + 一次性初始 secret */
export interface CreateAppResult {
  app: AdminApp
  secret: string
}

/** POST /apps/{appId}/rotate-secret；secret 仅此一次返回 */
export interface RotateSecretResult {
  appId: string
  secret: string
  secretType: string
  createdAt: string
  previousSecretExpiresAt: string | null
}

/** GET /apps/{appId}/usage 单日计数 */
export interface UsageItem {
  /** YYYY-MM-DD */
  date: string
  challenge: number
  verify: number
}

export interface UsageResult {
  appId: string
  items: UsageItem[]
}

/** POST /admin/v1/reload */
export interface ReloadResult {
  appCount: number
  reloadedAt: string
}

/** 服务端支持的行为验证码类型（服务接口文档-v1.md §3.1） */
export const CAPTCHA_TYPE_LABELS: Record<string, string> = {
  ALL: '全部（通用）',
  SLIDER: '滑动拼图',
  ROTATE: '旋转验证',
  CONCAT: '滑动还原',
  WORD_IMAGE_CLICK: '文字点选',
  POW: '工作量证明',
}

export function captchaTypeLabel(type: string): string {
  return CAPTCHA_TYPE_LABELS[type] ?? type
}

/**
 * 可管理背景图的资源类型（仅资源管理使用）。
 * - ALL 为通用资源：服务端 reload 时会注入 SLIDER / ROTATE / CONCAT / WORD_IMAGE_CLICK 四个图片类型池；
 * - POW 不需要背景图，因此不参与资源上传/管理。
 */
export const RESOURCE_CAPTCHA_TYPES = [
  'ALL',
  'SLIDER',
  'ROTATE',
  'CONCAT',
  'WORD_IMAGE_CLICK',
] as const
export type ResourceCaptchaType = (typeof RESOURCE_CAPTCHA_TYPES)[number]

/**
 * 应用可配置的验证码类型（与服务端 AppRegistry.KNOWN_TYPES 一致）。
 * POW 是工作量证明，不需要背景图，所以只出现在应用配置中，不参与资源上传。
 */
export const APP_CAPTCHA_TYPES = [
  'SLIDER',
  'ROTATE',
  'CONCAT',
  'WORD_IMAGE_CLICK',
  'POW',
] as const
export type AppCaptchaType = (typeof APP_CAPTCHA_TYPES)[number]

/** 资源存储方式：内置 classpath / 本地磁盘 / 又拍云 OSS */
export type ResourceStorageType = 'CLASSPATH' | 'LOCAL' | 'OSS'

export const RESOURCE_STORAGE_LABELS: Record<string, string> = {
  CLASSPATH: '内置',
  LOCAL: '本地',
  OSS: '又拍云',
}

export function resourceStorageLabel(storageType: string): string {
  return RESOURCE_STORAGE_LABELS[storageType] ?? storageType
}

/** 上传时允许选择的存储方式（CLASSPATH 为内置资源，不支持上传） */
export const UPLOAD_STORAGE_OPTIONS: ReadonlyArray<{
  value: Extract<ResourceStorageType, 'LOCAL' | 'OSS'>
  label: string
  hint: string
}> = [
  { value: 'LOCAL', label: '本地存储', hint: '保存到服务端本地目录，由管理端鉴权后下发' },
  { value: 'OSS', label: '又拍云 OSS', hint: '上传到又拍云，需服务端配置 CK_OSS_* 后才能使用' },
]

/** 管理端资源（GET /admin/v1/resources） */
export interface ResourceItem {
  id: number
  captchaType: string
  storageType: ResourceStorageType | string
  originalName: string | null
  contentType: string | null
  sizeBytes: number
  width: number | null
  height: number | null
  tag: string | null
  enabled: boolean
  /** OSS 资源的公网地址；本地/内置资源为 null */
  publicUrl: string | null
  createdAt: string | null
}

/** 上传资源参数（multipart/form-data） */
export interface ResourceUploadInput {
  file: File
  captchaType: string
  storageType: Extract<ResourceStorageType, 'LOCAL' | 'OSS'>
  tag: string
}

/** 单张图片上传上限 5MB（与服务端 spring.servlet.multipart.max-file-size 一致） */
export const RESOURCE_MAX_UPLOAD_BYTES = 5 * 1024 * 1024

/** 资源全局设置（GET/PUT /resources/settings） */
export interface ResourceSettings {
  /**
   * OSS 缩略图后缀：留空表示原图；非空必须 ! 开头，长度 2~65，
   * 仅允许字母、数字与 ! _ . , -；服务端会追加到 OSS publicUrl 末尾。
   */
  ossThumbnailSuffix: string
}

/* ==========================================================================
 * v1.1 客户门户扩展（管理接口文档 v1 §5）
 * ========================================================================== */

/** 通用分页响应（§5.2 / §5.4） */
export interface PageResult<T> {
  items: T[]
  page: number
  size: number
  total: number
}

/** 分页查询公共参数（page 从 1 开始，size 1~100） */
export interface PageQuery {
  page: number
  size: number
}

/* ------------------------------ 5.2 客户用户 ------------------------------ */

export type AdminUserStatus = 'ACTIVE' | 'DISABLED'

export const USER_STATUS_LABELS: Record<string, string> = {
  ACTIVE: '正常',
  DISABLED: '已禁用',
}

export function userStatusLabel(status: string): string {
  return USER_STATUS_LABELS[status] ?? status
}

/** GET /admin/v1/users 列表元素 */
export interface AdminUser {
  id: number
  email: string
  nickname: string
  planCode: string
  planName: string
  status: AdminUserStatus | string
  emailVerified: boolean
  appCount: number
  createdAt: string
  lastLoginAt: string | null
}

/** GET /admin/v1/users 查询参数 */
export interface UserListQuery extends PageQuery {
  /** 匹配邮箱 / 昵称；空字符串表示不过滤 */
  keyword?: string
  /** 套餐编码；空字符串表示不过滤 */
  planCode?: string
  /** ACTIVE / DISABLED；空字符串表示不过滤 */
  status?: AdminUserStatus | ''
}

/** GET /admin/v1/users/{id} 中的应用条目 */
export interface UserAppItem {
  appId: string
  name: string
  enabled: boolean
  planCode: string | null
  createdAt: string
}

/** GET /admin/v1/users/{id} */
export interface UserDetailResult {
  user: AdminUser
  apps: UserAppItem[]
}

/** PUT /admin/v1/users/{id}/plan */
export interface UserPlanResult {
  user: AdminUser
  /** 本次切换套餐时同步配置的自助应用数量 */
  syncedApps: number
}

/* ------------------------------ 5.3 套餐管理 ------------------------------ */

/** 套餐数据结构（GET/POST/PUT /admin/v1/plans） */
export interface Plan {
  code: string
  name: string
  description: string | null
  maxApps: number
  allowedTypes: string[]
  quotas: AppQuotas
  ticketTtlSeconds: number
  enabled: boolean
  sortOrder: number
  userCount: number
  appCount: number
  /** 内置套餐允许改配置但不允许删除 */
  builtin: boolean
}

/** 套餐可写字段（PUT 不含 code；POST 额外提交 code） */
export interface PlanPayload {
  name: string
  description: string | null
  maxApps: number
  allowedTypes: string[]
  quotas: AppQuotas
  ticketTtlSeconds: number
  enabled: boolean
  sortOrder: number
}

export interface CreatePlanPayload extends PlanPayload {
  code: string
}

/** PUT /admin/v1/plans/{code}：返回更新后的套餐与同步应用数 */
export interface PlanUpdateResult {
  plan: Plan
  /** 保存时同步了配置的自助应用数量 */
  syncedApps: number
}

/** 套餐编码规则：与服务端一致，大写字母开头，3~32 位大写字母/数字/下划线 */
export const PLAN_CODE_PATTERN = /^[A-Z][A-Z0-9_]{2,31}$/

/** maxApps 允许范围（§5.3） */
export const PLAN_MAX_APPS_MIN = 1
export const PLAN_MAX_APPS_MAX = 1000

/** 内置套餐编码（内置 TRIAL 不允许停用/删除） */
export const BUILTIN_TRIAL_PLAN_CODE = 'TRIAL'

/* ------------------------------ 5.4 操作审计 ------------------------------ */

/** GET /admin/v1/audit 列表元素 */
export interface AuditItem {
  id: number
  email: string | null
  /** 操作者来源：USER（客户用户）/ ADMIN（管理员）等，服务端可扩展 */
  actor: string
  /** 动作编码，例如 APP_CREATE */
  action: string
  /** 服务端返回的中文动作名；为空时前端按本地映射兜底 */
  actionLabel: string | null
  /** 操作目标，例如 appId */
  target: string | null
  ip: string | null
  detail: string | null
  createdAt: string
}

/** GET /admin/v1/audit 查询参数（from/to 最大跨度 90 天） */
export interface AuditListQuery extends PageQuery {
  action?: string
  keyword?: string
  /** YYYY-MM-DD */
  from?: string
  /** YYYY-MM-DD */
  to?: string
}

export const AUDIT_ACTOR_LABELS: Record<string, string> = {
  USER: '客户用户',
  ADMIN: '管理员',
  SYSTEM: '系统',
}

export function auditActorLabel(actor: string): string {
  return AUDIT_ACTOR_LABELS[actor] ?? actor
}

/**
 * 审计动作中文标签兜底映射。
 * 契约只给出示例，服务端返回 actionLabel 时以服务端为准；未知动作原样展示。
 */
export const AUDIT_ACTION_LABELS: Record<string, string> = {
  USER_REGISTER: '用户注册',
  USER_LOGIN: '用户登录',
  USER_LOGIN_FAILED: '登录失败',
  USER_LOGOUT: '退出登录',
  USER_LOGOUT_ALL: '退出所有设备',
  USER_PASSWORD_CHANGE: '修改密码',
  USER_PASSWORD_CHANGE_FAILED: '修改密码失败',
  USER_PASSWORD_RESET: '重置密码',
  EMAIL_CODE_SEND: '发送邮箱验证码',
  APP_CREATE: '创建应用',
  APP_UPDATE: '重命名应用',
  APP_ENABLE: '启用应用',
  APP_DISABLE: '停用应用',
  APP_DELETE: '删除应用',
  APP_SECRET_ROTATE: '轮换应用密钥',
  USER_ENABLE: '启用用户',
  USER_DISABLE: '禁用用户',
  USER_PLAN_CHANGE: '调整用户套餐',
  PLAN_CREATE: '创建套餐',
  PLAN_UPDATE: '更新套餐',
  PLAN_DELETE: '删除套餐',
  PLAN_ENABLE: '启用套餐',
  PLAN_DISABLE: '停用套餐',
  RESOURCE_UPLOAD: '上传背景图',
  RESOURCE_BATCH_UPLOAD: '批量上传背景图',
  RESOURCE_ENABLE: '启用背景图',
  RESOURCE_DISABLE: '停用背景图',
  RESOURCE_DELETE: '删除背景图',
  RESOURCE_SETTINGS_UPDATE: '更新资源设置',
  ADMIN_APP_CREATE: '管理端创建应用',
  ADMIN_APP_UPDATE: '管理端更新应用',
  ADMIN_APP_DELETE: '管理端删除应用',
  ADMIN_APP_ENABLE: '管理端启用应用',
  ADMIN_APP_DISABLE: '管理端停用应用',
  ADMIN_APP_SECRET_ROTATE: '管理端轮换密钥',
}

/** 动作筛选下拉选项（稳定排序，未知动作可另行并入） */
export const AUDIT_ACTION_OPTIONS: ReadonlyArray<{ value: string; label: string }> = [
  'USER_REGISTER',
  'USER_LOGIN',
  'USER_LOGIN_FAILED',
  'USER_LOGOUT',
  'USER_LOGOUT_ALL',
  'USER_PASSWORD_CHANGE',
  'USER_PASSWORD_CHANGE_FAILED',
  'USER_PASSWORD_RESET',
  'EMAIL_CODE_SEND',
  'APP_CREATE',
  'APP_UPDATE',
  'APP_ENABLE',
  'APP_DISABLE',
  'APP_DELETE',
  'APP_SECRET_ROTATE',
  'USER_ENABLE',
  'USER_DISABLE',
  'USER_PLAN_CHANGE',
  'PLAN_CREATE',
  'PLAN_UPDATE',
  'PLAN_DELETE',
  'PLAN_ENABLE',
  'PLAN_DISABLE',
  'RESOURCE_UPLOAD',
  'RESOURCE_BATCH_UPLOAD',
  'RESOURCE_ENABLE',
  'RESOURCE_DISABLE',
  'RESOURCE_DELETE',
  'RESOURCE_SETTINGS_UPDATE',
  'ADMIN_APP_CREATE',
  'ADMIN_APP_UPDATE',
  'ADMIN_APP_DELETE',
  'ADMIN_APP_ENABLE',
  'ADMIN_APP_DISABLE',
  'ADMIN_APP_SECRET_ROTATE',
].map((value) => ({ value, label: AUDIT_ACTION_LABELS[value] ?? value }))

export function auditActionLabel(item: Pick<AuditItem, 'action' | 'actionLabel'>): string {
  const fromServer = item.actionLabel?.trim()
  if (fromServer) return fromServer
  return AUDIT_ACTION_LABELS[item.action] ?? item.action
}

/* ------------------------------ 5.5 批量上传 ------------------------------ */

/** 单批最多文件数（§5.5） */
export const RESOURCE_BATCH_MAX_FILES = 20

/** 单批总大小上限 50MB（§5.5） */
export const RESOURCE_BATCH_MAX_TOTAL_BYTES = 50 * 1024 * 1024

/** 批量上传逐文件结果中的错误 */
export interface BatchUploadError {
  code: number
  msg: string
}

/** 批量上传逐文件结果 */
export interface BatchUploadResultItem {
  fileName: string
  success: boolean
  resource: ResourceItem | null
  error: BatchUploadError | null
}

/** POST /admin/v1/resources/batch 响应 data */
export interface BatchUploadResult {
  successCount: number
  failureCount: number
  results: BatchUploadResultItem[]
}

/** 批量上传参数（multipart/form-data：files 可重复 + captchaType/storageType/tag） */
export interface BatchUploadInput {
  files: File[]
  captchaType: string
  storageType: Extract<ResourceStorageType, 'LOCAL' | 'OSS'>
  tag: string
}

