/**
 * 线上人机验证封装。
 *
 * 使用 npm 线上版本 `@cikian/captcha-web`（默认从官方 CDN
 * `https://cdn.cap.cikian.cn/assets/tac` 加载 tac 资源），
 * 浏览器只调用同源 `/api/captcha/challenge` 与 `/api/captcha/verify`。
 * 不引入仓库内 frontend/packages 的本地包，也不自行复制 tac 文件。
 */
import { createCaptcha, isSupported, type CaptchaInstance, type CaptchaType } from '@cikian/captcha-web'
import { isMockEnabled } from '@/api/client'

/** 用户主动关闭验证码（属于正常操作，不提示错误） */
export class CaptchaCancelledError extends Error {
  constructor() {
    super('用户取消人机验证')
    this.name = 'CaptchaCancelledError'
  }
}

/** 验证码无法完成（资源加载失败、超时、ticket 缺失等） */
export class CaptchaOpenError extends Error {
  readonly reason: string

  constructor(reason: string, message: string) {
    super(message)
    this.name = 'CaptchaOpenError'
    this.reason = reason
  }
}

const instances = new Map<string, CaptchaInstance>()

function getInstance(type?: CaptchaType): CaptchaInstance {
  const key = type ?? 'default'
  const cached = instances.get(key)
  if (cached) return cached
  const instance = createCaptcha({
    challengeUrl: '/api/captcha/challenge',
    verifyUrl: '/api/captcha/verify',
    ...(type ? { type } : {}),
    locale: 'zh-CN',
    closeOnMaskClick: true,
    closeOnEscape: true,
    onError: (error) => {
      // 只记录错误原因，不输出 ticket / 轨迹等敏感数据
      console.warn('[captcha]', error.reason)
    },
  })
  instances.set(key, instance)
  return instance
}

function errorMessage(reason: string): string {
  switch (reason) {
    case 'resource-load':
      return '验证码资源加载失败，请检查网络或稍后重试。'
    case 'timeout':
      return '验证超时，请重新验证。'
    case 'ticket-missing':
      return '验证服务未返回 ticket，请稍后重试或联系平台支持。'
    case 'challenge-failed':
      return '验证码初始化失败，请稍后重试。'
    case 'unsupported':
      return '当前环境不支持人机验证（需在浏览器中操作）。'
    case 'destroyed':
      return '人机验证已关闭，请重新操作。'
    case 'init-failed':
      return '人机验证初始化失败，请稍后重试。'
    default:
      return '人机验证未完成，请重试。'
  }
}

/**
 * 打开线上验证码，成功返回一次性 ticket。
 * - 用户关闭：抛 CaptchaCancelledError；
 * - 资源/网络等问题：抛 CaptchaOpenError（reason 可用于提示或重试）。
 */
export async function openCaptcha(type?: CaptchaType): Promise<string> {
  if (isMockEnabled()) {
    // mock 模式不访问 /api/captcha（后端未启动也能自测页面流程）
    await new Promise((resolve) => setTimeout(resolve, 450))
    return `mock-ticket-${Date.now().toString(36)}`
  }
  if (!isSupported()) {
    throw new CaptchaOpenError('unsupported', errorMessage('unsupported'))
  }
  try {
    return await getInstance(type).open()
  } catch (error) {
    const reason =
      typeof error === 'object' && error !== null && 'reason' in error
        ? String((error as { reason: unknown }).reason)
        : 'init-failed'
    if (reason === 'closed') throw new CaptchaCancelledError()
    throw new CaptchaOpenError(reason, errorMessage(reason))
  }
}

/** 销毁已创建的实例（通常无需调用；页面切换不会影响下一次 open） */
export function destroyCaptcha(): void {
  for (const instance of instances.values()) instance.destroy()
  instances.clear()
}
