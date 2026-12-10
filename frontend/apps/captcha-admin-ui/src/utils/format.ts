/** 展示层格式化工具（纯函数，无副作用） */

const dateTimeFormatter = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false,
})

const timeFormatter = new Intl.DateTimeFormat('zh-CN', {
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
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

export function formatTime(value: string | number | null | undefined): string {
  if (value === null || value === undefined || value === '') return EMPTY_PLACEHOLDER
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return String(value)
  return timeFormatter.format(date)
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

/** 字节数 → 人类可读大小（B / KB / MB） */
export function formatBytes(value: number | null | undefined): string {
  if (value === null || value === undefined || !Number.isFinite(value) || value < 0) {
    return EMPTY_PLACEHOLDER
  }
  if (value < 1024) return `${value} B`
  if (value < 1024 * 1024) return `${(value / 1024).toFixed(1)} KB`
  return `${(value / (1024 * 1024)).toFixed(2)} MB`
}

/** 秒 → 中文运行时长（天/小时/分/秒，保留最多两级） */
export function formatUptime(totalSeconds: number | null | undefined): string {
  if (totalSeconds === null || totalSeconds === undefined || !Number.isFinite(totalSeconds)) {
    return EMPTY_PLACEHOLDER
  }
  const seconds = Math.max(0, Math.floor(totalSeconds))
  const days = Math.floor(seconds / 86400)
  const hours = Math.floor((seconds % 86400) / 3600)
  const minutes = Math.floor((seconds % 3600) / 60)
  const secs = seconds % 60

  if (days > 0) return `${days} 天 ${hours} 小时`
  if (hours > 0) return `${hours} 小时 ${minutes} 分`
  if (minutes > 0) return `${minutes} 分 ${secs} 秒`
  return `${secs} 秒`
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

/** 时间戳距今的简短描述，用于“更新于 x 秒前/分钟前” */
export function formatAgo(timestamp: number | null | undefined, now: number = Date.now()): string {
  if (!timestamp) return '尚未同步'
  const seconds = Math.max(0, Math.round((now - timestamp) / 1000))
  if (seconds < 5) return '刚刚更新'
  if (seconds < 60) return `${seconds} 秒前更新`
  const minutes = Math.floor(seconds / 60)
  if (minutes < 60) return `${minutes} 分钟前更新`
  const hours = Math.floor(minutes / 60)
  return `${hours} 小时前更新`
}
