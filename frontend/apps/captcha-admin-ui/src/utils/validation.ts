/**
 * 应用表单校验（与服务端 AppRegistry 的约束保持一致）。
 * 服务端仍会二次校验，这里用于即时反馈并减少无效请求。
 */
import {
  APP_ID_PATTERN,
  APP_QUOTA_MAX,
  TICKET_TTL_MAX,
  TICKET_TTL_MIN,
} from '@/api/types'

export function validateAppId(value: string): string {
  const appId = value.trim()
  if (!appId) return '请输入 appId。'
  if (!APP_ID_PATTERN.test(appId)) {
    return 'appId 需为 3~32 位，以小写字母或数字开头，只能包含小写字母、数字、下划线和短横线。'
  }
  return ''
}

export function validateQuota(value: number, label: string): string {
  if (!Number.isFinite(value) || !Number.isInteger(value)) return `${label}必须为整数。`
  if (value <= 0) return `${label}必须为正整数。`
  if (value > APP_QUOTA_MAX) return `${label}不能超过 ${APP_QUOTA_MAX.toLocaleString('zh-CN')}。`
  return ''
}

export function validateTicketTtl(value: number): string {
  if (!Number.isFinite(value) || !Number.isInteger(value)) return 'Ticket TTL 必须为整数秒。'
  if (value < TICKET_TTL_MIN || value > TICKET_TTL_MAX) {
    return `Ticket TTL 必须在 ${TICKET_TTL_MIN}~${TICKET_TTL_MAX} 秒之间。`
  }
  return ''
}

function isIpv4(value: string): boolean {
  const parts = value.split('.')
  if (parts.length !== 4) return false
  return parts.every((part) => {
    if (!/^\d{1,3}$/.test(part)) return false
    if (part.length > 1 && part.startsWith('0')) return false
    const number = Number(part)
    return number >= 0 && number <= 255
  })
}

function isIpv6(value: string): boolean {
  if (!value.includes(':')) return false
  try {
    // 浏览器 URL 解析器会严格校验 IPv6 字面量
    // eslint-disable-next-line no-new
    new URL(`http://[${value}]/`)
    return true
  } catch {
    return false
  }
}

/** 单条 IP / CIDR：支持 IPv4、IPv6，以及可选的 /0-32、/0-128 前缀 */
export function isValidIpOrCidr(value: string): boolean {
  const entry = value.trim()
  if (!entry) return false
  const parts = entry.split('/')
  if (parts.length > 2) return false
  const ip = parts[0]
  const ipv4 = isIpv4(ip)
  const ipv6 = !ipv4 && isIpv6(ip)
  if (!ipv4 && !ipv6) return false
  if (parts.length === 1) return true
  const prefixRaw = parts[1]
  if (!/^\d{1,3}$/.test(prefixRaw)) return false
  const prefix = Number(prefixRaw)
  return ipv4 ? prefix >= 0 && prefix <= 32 : prefix >= 0 && prefix <= 128
}

/** 解析逗号/空白/换行分隔的 IP/CIDR 文本；返回去重后的列表与非法项 */
export function parseAllowedIps(text: string): { values: string[]; invalid: string[] } {
  const tokens = text
    .split(/[\s,，]+/)
    .map((token) => token.trim())
    .filter(Boolean)
  const values: string[] = []
  const invalid: string[] = []
  const seen = new Set<string>()
  for (const token of tokens) {
    if (!isValidIpOrCidr(token)) {
      invalid.push(token)
      continue
    }
    if (!seen.has(token)) {
      seen.add(token)
      values.push(token)
    }
  }
  return { values, invalid }
}

/**
 * OSS 缩略图后缀校验：
 * - 留空合法（表示原图）；
 * - 非空必须以 ! 开头，总长度 2~65，只允许字母、数字与 ! _ . , -
 */
export function validateOssThumbnailSuffix(value: string): string {
  const suffix = value.trim()
  if (!suffix) return ''
  if (!suffix.startsWith('!')) return '后缀必须以 ! 开头，例如 !default。'
  if (suffix.length < 2) return '后缀长度至少 2 个字符（包含开头的 !）。'
  if (suffix.length > 65) return '后缀长度不能超过 65 个字符。'
  if (!/^![A-Za-z0-9_.,-]+$/.test(suffix)) {
    return '后缀只允许字母、数字以及 ! _ . , - 这些字符。'
  }
  return ''
}
