/**
 * 门户错误码 → 中文提示映射。
 * 错误码来源：docs/接口文档/用户端接口文档-v1.md §5。
 */

/** 业务码常量 */
export const PortalErrorCode = {
  OK: 200,
  /** 403：参数非法 / 密码不合规（HTTP 400） */
  BAD_REQUEST: 403,
  /** 4012：未登录或会话已过期（HTTP 401） */
  UNAUTHORIZED: 4012,
  /** 4032：无权限（HTTP 403） */
  FORBIDDEN: 4032,
  /** 4100：邮箱验证码错误或已过期 */
  EMAIL_CODE_INVALID: 4100,
  /** 4101：邮箱或密码错误 / 当前密码错误 */
  CREDENTIALS_INVALID: 4101,
  /** 4102：尝试次数过多，账号临时锁定 */
  ACCOUNT_LOCKED: 4102,
  /** 4103：账号已被禁用（HTTP 403） */
  ACCOUNT_DISABLED: 4103,
  /** 4104：需要先完成人机验证 */
  CAPTCHA_REQUIRED: 4104,
  /** 4105：人机验证 ticket 无效或已使用 */
  CAPTCHA_TICKET_INVALID: 4105,
  /** 4106：应用数量已达套餐上限 */
  APP_LIMIT_REACHED: 4106,
  /** 4107：应用或资源不存在（HTTP 404） */
  NOT_FOUND: 4107,
  /** 4108：邮箱已注册 */
  EMAIL_TAKEN: 4108,
  /** 4109：套餐不可用 */
  PLAN_UNAVAILABLE: 4109,
  /** 4291：请求过于频繁（HTTP 429） */
  RATE_LIMITED: 4291,
  /** 5000：内部错误（HTTP 500） */
  INTERNAL: 5000,
  /** 0：本地网络错误（非服务端返回） */
  NETWORK: 0,
} as const

export interface PortalApiErrorInit {
  code: number
  httpStatus?: number
  serverMessage?: string
  retryAfterSeconds?: number
  data?: unknown
  cause?: unknown
}

/** 统一门户错误对象；不包含凭据等敏感信息 */
export class PortalApiError extends Error {
  readonly code: number
  readonly httpStatus?: number
  readonly serverMessage?: string
  readonly retryAfterSeconds?: number
  readonly data?: unknown
  readonly retryable: boolean

  constructor(init: PortalApiErrorInit) {
    super(init.serverMessage || `门户接口错误（code=${init.code}）`)
    this.name = 'PortalApiError'
    this.code = init.code
    this.httpStatus = init.httpStatus
    this.serverMessage = init.serverMessage
    this.retryAfterSeconds = init.retryAfterSeconds
    this.data = init.data
    this.retryable = isRetryable(init.code, init.httpStatus)
    if (init.cause !== undefined) {
      ;(this as { cause?: unknown }).cause = init.cause
    }
  }
}

export function isPortalApiError(value: unknown): value is PortalApiError {
  return value instanceof PortalApiError
}

function isRetryable(code: number, httpStatus?: number): boolean {
  if (code === PortalErrorCode.RATE_LIMITED) return true
  if (code === PortalErrorCode.INTERNAL) return true
  if (code === PortalErrorCode.NETWORK) return true
  if (code === PortalErrorCode.UNAUTHORIZED) return false
  if (httpStatus !== undefined && httpStatus >= 500) return true
  return false
}

export interface ErrorDisplay {
  /** 简短标题，用于 toast / 错误面板 */
  title: string
  /** 具体说明（已转为中文） */
  message: string
  /** 处置建议 */
  hint?: string
  retryable: boolean
  /** 是否属于会话失效（需要回登录页） */
  sessionExpired: boolean
  /** 是否需要用户完成人机验证 */
  captchaRequired: boolean
}

/** 把任意异常转换为可直接展示的中文提示 */
export function toErrorDisplay(error: unknown): ErrorDisplay {
  if (!isPortalApiError(error)) {
    return {
      title: '操作失败',
      message: '发生未知错误，请重试。',
      hint: '若持续失败，请查看浏览器控制台或稍后再试。',
      retryable: true,
      sessionExpired: false,
      captchaRequired: false,
    }
  }

  const suffix = `（错误码 ${error.code}）`
  const serverMessage = error.serverMessage?.trim()

  switch (error.code) {
    case PortalErrorCode.UNAUTHORIZED:
      return {
        title: '登录已失效',
        message: '当前会话已过期或尚未登录，请重新登录。',
        hint: '门户登录态有效期为 7 天，过期后需要重新登录。',
        retryable: false,
        sessionExpired: true,
        captchaRequired: false,
      }
    case PortalErrorCode.FORBIDDEN:
      return {
        title: '没有操作权限',
        message: '当前账号无权执行该操作。',
        hint: serverMessage,
        retryable: false,
        sessionExpired: false,
        captchaRequired: false,
      }
    case PortalErrorCode.EMAIL_CODE_INVALID:
      return {
        title: '验证码不可用',
        message: '邮箱验证码错误或已过期，请重新获取。',
        hint: '验证码 6 位数字，10 分钟内有效，最多校验 5 次。',
        retryable: false,
        sessionExpired: false,
        captchaRequired: false,
      }
    case PortalErrorCode.CREDENTIALS_INVALID:
      return {
        title: '邮箱或密码错误',
        message: '邮箱与密码不匹配；修改密码时表示当前密码错误。',
        hint: '连续输错会触发人机验证与临时锁定，请确认后重试。',
        retryable: false,
        sessionExpired: false,
        captchaRequired: false,
      }
    case PortalErrorCode.ACCOUNT_LOCKED:
      return {
        title: '账号已临时锁定',
        message: '登录失败次数过多，账号已被临时锁定 15 分钟。',
        hint: '请等待锁定结束，或通过「忘记密码」重置密码。',
        retryable: false,
        sessionExpired: false,
        captchaRequired: false,
      }
    case PortalErrorCode.ACCOUNT_DISABLED:
      return {
        title: '账号已被禁用',
        message: '该邮箱账号已被禁用，无法登录。',
        hint: '如需恢复，请联系平台支持。',
        retryable: false,
        sessionExpired: false,
        captchaRequired: false,
      }
    case PortalErrorCode.CAPTCHA_REQUIRED:
      return {
        title: '需要完成人机验证',
        message: '检测到登录尝试异常，请先完成一次安全验证。',
        hint: '完成验证后会自动重试登录。',
        retryable: true,
        sessionExpired: false,
        captchaRequired: true,
      }
    case PortalErrorCode.CAPTCHA_TICKET_INVALID:
      return {
        title: '人机验证已失效',
        message: '验证 ticket 无效或已被使用，请重新完成验证。',
        hint: 'ticket 一次性、默认 120 秒有效，并绑定 IP 与 UA。',
        retryable: true,
        sessionExpired: false,
        captchaRequired: true,
      }
    case PortalErrorCode.APP_LIMIT_REACHED: {
      const maxApps = readNumberField(error.data, 'maxApps')
      return {
        title: '应用数量已达上限',
        message: maxApps
          ? `当前套餐最多创建 ${maxApps} 个应用，已无剩余额度。`
          : '当前套餐可创建的应用数量已达上限。',
        hint: '升级到专业版可创建更多应用（专业版即将上线）。',
        retryable: false,
        sessionExpired: false,
        captchaRequired: false,
      }
    }
    case PortalErrorCode.NOT_FOUND:
      return {
        title: '资源不存在',
        message: '目标应用或资源不存在，可能已被删除。',
        hint: '返回应用列表刷新后重试。',
        retryable: false,
        sessionExpired: false,
        captchaRequired: false,
      }
    case PortalErrorCode.EMAIL_TAKEN:
      return {
        title: '邮箱已注册',
        message: '该邮箱已注册 CikVerify 账号，请直接登录或找回密码。',
        hint: '如忘记密码，可使用「忘记密码」重置。',
        retryable: false,
        sessionExpired: false,
        captchaRequired: false,
      }
    case PortalErrorCode.PLAN_UNAVAILABLE:
      return {
        title: '套餐不可用',
        message: '当前套餐暂不可用，请联系平台支持。',
        hint: serverMessage,
        retryable: false,
        sessionExpired: false,
        captchaRequired: false,
      }
    case PortalErrorCode.RATE_LIMITED: {
      const wait = error.retryAfterSeconds
        ? `请在 ${error.retryAfterSeconds} 秒后重试。`
        : '请稍后重试。'
      return {
        title: '请求过于频繁',
        message: '操作触发了频率限制。',
        hint: wait,
        retryable: true,
        sessionExpired: false,
        captchaRequired: false,
      }
    }
    case PortalErrorCode.INTERNAL:
      return {
        title: '服务端内部错误',
        message: serverMessage ? `${serverMessage}${suffix}` : `服务端处理请求时发生异常。${suffix}`,
        hint: '可稍后重试；若持续失败请联系平台支持。',
        retryable: true,
        sessionExpired: false,
        captchaRequired: false,
      }
    case PortalErrorCode.NETWORK:
      return {
        title: '无法连接服务端',
        message: '网络请求失败，未收到服务端响应。',
        hint: '请检查网络或稍后重试；本地开发请确认 captcha-server 已启动（8088）。',
        retryable: true,
        sessionExpired: false,
        captchaRequired: false,
      }
    case PortalErrorCode.BAD_REQUEST:
      return {
        title: '请求未通过校验',
        message: serverMessage ? `${serverMessage}${suffix}` : `请求参数不符合要求。${suffix}`,
        hint: '请根据提示修正后重试。',
        retryable: false,
        sessionExpired: false,
        captchaRequired: false,
      }
    default: {
      if (error.httpStatus === 404) {
        return {
          title: '接口不存在',
          message: `未找到该门户接口（HTTP 404）。`,
          hint: '请确认 VITE_PORTAL_API_BASE（默认 /portal/v1）与 Nginx 反代路径一致。',
          retryable: false,
          sessionExpired: false,
          captchaRequired: false,
        }
      }
      return {
        title: '操作失败',
        message: serverMessage ? `${serverMessage}${suffix}` : `请求失败${suffix}。`,
        hint: error.retryable ? '可稍后重试。' : undefined,
        retryable: error.retryable,
        sessionExpired: false,
        captchaRequired: false,
      }
    }
  }
}

function readNumberField(data: unknown, key: string): number | null {
  if (typeof data !== 'object' || data === null) return null
  const value = (data as Record<string, unknown>)[key]
  return typeof value === 'number' ? value : null
}
