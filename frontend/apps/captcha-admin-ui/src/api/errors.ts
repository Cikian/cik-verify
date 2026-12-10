/**
 * 管理面错误码 → 中文提示映射。
 * 错误码来自 docs/接口文档/管理接口文档-v1.md 与 docs/接口文档/服务接口文档-v1.md（管理面复用同一套业务码风格）。
 */

/** 业务码常量 */
export const AdminErrorCode = {
  OK: 200,
  /** 4011：管理端未授权（HTTP 401） */
  UNAUTHORIZED: 4011,
  /** 4031：管理端 IP 不允许（HTTP 403） */
  IP_FORBIDDEN: 4031,
  /** 4010：签名/时间戳/nonce 非法（管理面一般不应出现） */
  SIGNATURE_INVALID: 4010,
  /** 4030：应用禁用 / IP 不允许 */
  APP_FORBIDDEN: 4030,
  /** 4290：配额超限（HTTP 429） */
  RATE_LIMITED: 4290,
  /** 5000：服务端内部错误 */
  INTERNAL: 5000,
  /** 4000：challenge 失效 / 类型不支持 */
  INVALID_CHALLENGE: 4000,
  /** 4001：轨迹校验失败 */
  VERIFY_FAILED: 4001,
  /** 403：参数非法 */
  BAD_REQUEST: 403,
  /** 本地网络错误（非服务端返回） */
  NETWORK: 0,
} as const

export interface AdminApiErrorInit {
  code: number
  httpStatus?: number
  serverMessage?: string
  retryAfterSeconds?: number
  cause?: unknown
}

/** 统一的管理面错误对象；不包含 token 等敏感信息 */
export class AdminApiError extends Error {
  readonly code: number
  readonly httpStatus?: number
  readonly serverMessage?: string
  readonly retryAfterSeconds?: number
  readonly retryable: boolean

  constructor(init: AdminApiErrorInit) {
    super(init.serverMessage || `管理员接口错误（code=${init.code}）`)
    this.name = 'AdminApiError'
    this.code = init.code
    this.httpStatus = init.httpStatus
    this.serverMessage = init.serverMessage
    this.retryAfterSeconds = init.retryAfterSeconds
    this.retryable = isRetryable(init.code, init.httpStatus)
    if (init.cause !== undefined) {
      ;(this as { cause?: unknown }).cause = init.cause
    }
  }
}

export function isAdminApiError(value: unknown): value is AdminApiError {
  return value instanceof AdminApiError
}

function isRetryable(code: number, httpStatus?: number): boolean {
  if (code === AdminErrorCode.RATE_LIMITED) return true
  if (code === AdminErrorCode.INTERNAL) return true
  if (code === AdminErrorCode.NETWORK) return true
  if (code === AdminErrorCode.UNAUTHORIZED || code === AdminErrorCode.IP_FORBIDDEN) return false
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
}

/** 把任意异常转换为可直接展示的中文提示 */
export function toErrorDisplay(error: unknown): ErrorDisplay {
  if (!isAdminApiError(error)) {
    return {
      title: '操作失败',
      message: '发生未知错误，请重试。',
      hint: '若持续失败，请查看浏览器控制台与服务端日志。',
      retryable: true,
      sessionExpired: false,
    }
  }

  const suffix = `（错误码 ${error.code}）`

  switch (error.code) {
    case AdminErrorCode.UNAUTHORIZED:
      return {
        title: '管理端未授权',
        message: `登录会话无效或已过期，请重新登录。${suffix}`,
        hint: '用户名或密码由服务端环境变量 CAPTCHA_ADMIN_USERNAME / CAPTCHA_ADMIN_PASSWORD 配置。',
        retryable: false,
        sessionExpired: true,
      }
    case AdminErrorCode.IP_FORBIDDEN:
      return {
        title: '来源 IP 不允许',
        message: `当前访问 IP 不在管理端 IP 白名单内。${suffix}`,
        hint: '请联系运维把当前出口 IP 加入 captcha-server.admin.allowed-ips 后重试。',
        retryable: false,
        sessionExpired: false,
      }
    case AdminErrorCode.RATE_LIMITED: {
      const wait = error.retryAfterSeconds ? `请在 ${error.retryAfterSeconds} 秒后重试。` : '请稍后重试。'
      return {
        title: '请求超出配额',
        message: `管理接口触发频率限制。${suffix}`,
        hint: wait,
        retryable: true,
        sessionExpired: false,
      }
    }
    case AdminErrorCode.INTERNAL: {
      const serverMessage = error.serverMessage?.trim()
      return {
        title: '服务端内部错误',
        message: serverMessage
          ? `${serverMessage}${suffix}`
          : `管理服务处理请求时发生异常，配置未被修改。${suffix}`,
        hint: '可稍后重试；若持续失败请检查服务端日志。',
        retryable: true,
        sessionExpired: false,
      }
    }
    case AdminErrorCode.BAD_REQUEST: {
      const serverMessage = error.serverMessage?.trim()
      if (serverMessage?.includes('接口不存在')) {
        return {
          title: '接口不存在',
          message: '当前运行的服务端版本没有该管理接口。',
          hint: '请确认服务端已升级到包含该接口的版本，并检查 VITE_ADMIN_API_BASE 与 Nginx 反代路径。',
          retryable: false,
          sessionExpired: false,
        }
      }
      if (serverMessage?.includes('OSS')) {
        return {
          title: '又拍云存储不可用',
          message: `${serverMessage}${suffix}`,
          hint: '请在服务端配置 CK_OSS_ENABLED / CK_OSS_ENDPOINT / CK_OSS_BUCKET / CK_OSS_ACCESS_KEY / CK_OSS_SECRET_KEY 后重试，或改用「本地存储」。',
          retryable: false,
          sessionExpired: false,
        }
      }
      return {
        title: '请求未通过校验',
        message: serverMessage
          ? `${serverMessage}${suffix}`
          : `请求不符合接口契约，请检查参数后重试。${suffix}`,
        hint: '请根据提示修正后重试；若属于服务端配置问题，请联系运维。',
        retryable: false,
        sessionExpired: false,
      }
    }
    case AdminErrorCode.INVALID_CHALLENGE:
      return {
        title: '参数或类型不受支持',
        message: `服务端拒绝该请求。${suffix}`,
        hint: error.serverMessage,
        retryable: false,
        sessionExpired: false,
      }
    case AdminErrorCode.VERIFY_FAILED:
      return {
        title: '校验失败',
        message: `服务端返回校验失败。${suffix}`,
        hint: error.serverMessage,
        retryable: false,
        sessionExpired: false,
      }
    case AdminErrorCode.SIGNATURE_INVALID:
      return {
        title: '鉴权签名非法',
        message: `请求签名/时间戳校验失败。${suffix}`,
        hint: '请确认服务端与浏览器时间一致，并通过管理端口访问。',
        retryable: false,
        sessionExpired: false,
      }
    case AdminErrorCode.APP_FORBIDDEN:
      return {
        title: '应用不可用',
        message: `目标应用已禁用或来源 IP 不被允许。${suffix}`,
        hint: error.serverMessage,
        retryable: false,
        sessionExpired: false,
      }
    case AdminErrorCode.NETWORK:
      return {
        title: '无法连接管理服务',
        message: '网络请求失败，未收到服务端响应。',
        hint: '请检查网络、管理端口（默认 8089）或 Nginx 反代配置后重试。',
        retryable: true,
        sessionExpired: false,
      }
    default: {
      if (error.code === 413 || error.httpStatus === 413) {
        return {
          title: '上传内容过大',
          message: '图片或整批文件超过服务端限制。',
          hint: '单张图片上限 5MB、批量上传整批上限 50MB（最多 20 张），请压缩或减少文件后重试。',
          retryable: false,
          sessionExpired: false,
        }
      }
      if (error.httpStatus === 404) {
        return {
          title: '接口不存在',
          message: `未找到该管理接口（HTTP 404）。`,
          hint: '请确认 VITE_ADMIN_API_BASE（默认 /admin/v1）与 Nginx 反代路径一致，且访问的是管理端口。',
          retryable: false,
          sessionExpired: false,
        }
      }
      return {
        title: '操作失败',
        message: `服务端返回异常${suffix}。`,
        hint: error.serverMessage,
        retryable: error.retryable,
        sessionExpired: false,
      }
    }
  }
}
