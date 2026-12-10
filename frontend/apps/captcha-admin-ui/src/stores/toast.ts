import { ref, type Ref } from 'vue'

export type ToastKind = 'success' | 'error' | 'warning' | 'info'

export interface ToastItem {
  id: number
  kind: ToastKind
  title: string
  message?: string
}

export interface ToastInput {
  kind: ToastKind
  title: string
  message?: string
  /** 自动关闭时间（毫秒），0 表示不自动关闭 */
  durationMs?: number
}

const DEFAULT_DURATION: Record<ToastKind, number> = {
  success: 5000,
  info: 5000,
  warning: 7000,
  error: 9000,
}

const items: Ref<ToastItem[]> = ref([])
let sequence = 0
const timers = new Map<number, ReturnType<typeof setTimeout>>()

export function dismissToast(id: number): void {
  const timer = timers.get(id)
  if (timer) {
    clearTimeout(timer)
    timers.delete(id)
  }
  items.value = items.value.filter((item) => item.id !== id)
}

export function pushToast(input: ToastInput): number {
  const id = (sequence += 1)
  items.value = [...items.value, { id, kind: input.kind, title: input.title, message: input.message }]
  const duration = input.durationMs ?? DEFAULT_DURATION[input.kind]
  if (duration > 0) {
    timers.set(
      id,
      setTimeout(() => dismissToast(id), duration),
    )
  }
  return id
}

export function clearToasts(): void {
  for (const timer of timers.values()) clearTimeout(timer)
  timers.clear()
  items.value = []
}

export function useToasts() {
  return { items, pushToast, dismissToast, clearToasts }
}
