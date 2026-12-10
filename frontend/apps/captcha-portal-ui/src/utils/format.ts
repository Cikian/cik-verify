/** 展示层格式化工具（纯函数，无副作用） */

const dateTimeFormatter = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false,
})

const dateFormatter = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
})

const numberFormatter = new Intl.NumberFormat('zh-CN')

export const EMPTY_PLACEHOLDER = '—'

/** 任意时间戳 / ISO 字符串 → 本地日期时间；非法输入回退为原值 */
export function formatDateTime(value: string | number | null | undefined): string {
  if (value === null || value === undefined || value === '') return EMPTY_PLACEHOLDER
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return String(value)
  return dateTimeFormatter.format(date)
}

export function formatDate(value: string | number | null | undefined): string {
  if (value === null || value === undefined || value === '') return EMPTY_PLACEHOLDER
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value)) {
    const [year, month, day] = value.split('-')
    return `${year}/${month}/${day}`
  }
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return String(value)
  return dateFormatter.format(date)
}

export function formatNumber(value: number | null | undefined): string {
  if (value === null || value === undefined || Number.isNaN(value)) return EMPTY_PLACEHOLDER
  return numberFormatter.format(value)
}

/** 大数字紧凑展示：12.3k / 1.2M */
export function formatCompact(value: number | null | undefined): string {
  if (value === null || value === undefined || Number.isNaN(value)) return EMPTY_PLACEHOLDER
  if (value >= 1_000_000) return `${(value / 1_000_000).toFixed(1)}M`
  if (value >= 10_000) return `${Math.round(value / 1000)}k`
  if (value >= 1000) return `${(value / 1000).toFixed(1)}k`
  return String(value)
}

/** Date → YYYY-MM-DD（本地时区，避免 toISOString 的 UTC 偏移） */
export function toDateInputValue(date: Date): string {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

export function todayDateInputValue(): string {
  return toDateInputValue(new Date())
}

export function addDays(date: Date, days: number): Date {
  const next = new Date(date)
  next.setDate(next.getDate() + days)
  return next
}

/** 解析 YYYY-MM-DD 为本地 Date；非法返回 null */
export function parseDateInput(value: string): Date | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return null
  const [year, month, day] = value.split('-').map(Number)
  const date = new Date(year, month - 1, day)
  if (date.getFullYear() !== year || date.getMonth() !== month - 1 || date.getDate() !== day) {
    return null
  }
  return date
}

/** 包含首尾的天数；非法范围返回 0 */
export function daysInclusive(from: string, to: string): number {
  const fromDate = parseDateInput(from)
  const toDate = parseDateInput(to)
  if (!fromDate || !toDate) return 0
  const diff = Math.round((toDate.getTime() - fromDate.getTime()) / 86_400_000)
  return diff < 0 ? 0 : diff + 1
}

/** 会话剩余时间的简短描述（用于控制台顶部提示） */
export function formatSessionRemaining(expiresAt: string | null | undefined): string {
  if (!expiresAt) return EMPTY_PLACEHOLDER
  const date = new Date(expiresAt)
  if (Number.isNaN(date.getTime())) return EMPTY_PLACEHOLDER
  const diffMinutes = Math.round((date.getTime() - Date.now()) / 60_000)
  if (diffMinutes <= 0) return '已过期'
  if (diffMinutes < 60) return `${diffMinutes} 分钟后`
  const hours = Math.floor(diffMinutes / 60)
  if (hours < 48) return `${hours} 小时后`
  return `${Math.floor(hours / 24)} 天后`
}
