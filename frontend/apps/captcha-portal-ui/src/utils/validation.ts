/** 表单校验（与服务端约束保持一致，用于即时反馈并减少无效请求） */

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/

/** 应用名称：1~40 字符，允许中文、字母、数字、空格与 - _ . */
export const APP_NAME_PATTERN = /^[\u4e00-\u9fa5A-Za-z0-9 ._-]+$/

export function validateEmail(value: string): string {
  const email = value.trim()
  if (!email) return '请输入邮箱地址。'
  if (!EMAIL_PATTERN.test(email)) return '邮箱格式不正确，请检查后重试。'
  if (email.length > 254) return '邮箱地址过长。'
  return ''
}

/** 密码：8~64 位，至少包含字母和数字 */
export function validatePassword(value: string): string {
  if (!value) return '请输入密码。'
  if (value.length < 8) return '密码至少 8 位。'
  if (value.length > 64) return '密码不能超过 64 位。'
  if (!/[A-Za-z]/.test(value)) return '密码必须包含字母。'
  if (!/\d/.test(value)) return '密码必须包含数字。'
  return ''
}

export type PasswordStrength = 'weak' | 'fair' | 'good' | 'strong'

export interface PasswordStrengthResult {
  level: PasswordStrength
  label: string
  /** 0~4，用于强度条 */
  score: number
}

/** 密码强度（仅用于提示，不替代服务端校验） */
export function passwordStrength(value: string): PasswordStrengthResult {
  if (!value) return { level: 'weak', label: '未输入', score: 0 }
  let score = 0
  if (value.length >= 8) score += 1
  if (value.length >= 12) score += 1
  if (/[A-Za-z]/.test(value) && /\d/.test(value)) score += 1
  if (/[^A-Za-z0-9]/.test(value)) score += 1
  if (score <= 1) return { level: 'weak', label: '弱', score: 1 }
  if (score === 2) return { level: 'fair', label: '一般', score: 2 }
  if (score === 3) return { level: 'good', label: '良好', score: 3 }
  return { level: 'strong', label: '强', score: 4 }
}

/** 邮箱验证码：6 位数字 */
export function validateEmailCode(value: string): string {
  const code = value.trim()
  if (!code) return '请输入邮箱验证码。'
  if (!/^\d{6}$/.test(code)) return '验证码为 6 位数字。'
  return ''
}

/** 应用名称 */
export function validateAppName(value: string): string {
  const name = value.trim()
  if (!name) return '请输入应用名称。'
  if (name.length > 40) return '应用名称不能超过 40 个字符。'
  if (!APP_NAME_PATTERN.test(name)) {
    return '应用名称只能包含中文、字母、数字、空格与 - _ .'
  }
  return ''
}
