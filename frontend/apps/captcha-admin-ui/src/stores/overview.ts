import { ref, type Ref } from 'vue'
import { adminApi } from '@/api/admin'
import { AdminApiError, isAdminApiError } from '@/api/errors'
import type { OverviewData } from '@/api/types'

/**
 * 总览数据单例：顶部服务状态与总览页面共享同一份数据，避免重复请求。
 * 服务端未就绪时保留上一次成功数据，并暴露错误与最后更新时间（用于“数据可能过期”提示）。
 */
const data: Ref<OverviewData | null> = ref(null)
const loading: Ref<boolean> = ref(false)
const refreshing: Ref<boolean> = ref(false)
const error: Ref<AdminApiError | null> = ref(null)
const lastUpdatedAt: Ref<number | null> = ref(null)

let inflight: Promise<void> | null = null

function normalizeError(value: unknown): AdminApiError {
  if (isAdminApiError(value)) return value
  return new AdminApiError({ code: 0, serverMessage: '未知错误' })
}

async function refresh(): Promise<void> {
  if (inflight) return inflight
  const hasData = data.value !== null
  if (hasData) refreshing.value = true
  else loading.value = true
  error.value = null
  inflight = (async () => {
    try {
      data.value = await adminApi.overview()
      lastUpdatedAt.value = Date.now()
    } catch (cause) {
      if (cause instanceof DOMException && cause.name === 'AbortError') return
      error.value = normalizeError(cause)
    } finally {
      loading.value = false
      refreshing.value = false
      inflight = null
    }
  })()
  return inflight
}

function reset(): void {
  data.value = null
  error.value = null
  lastUpdatedAt.value = null
  loading.value = false
  refreshing.value = false
  inflight = null
}

export function useOverviewStore() {
  return { data, loading, refreshing, error, lastUpdatedAt, refresh, reset }
}
