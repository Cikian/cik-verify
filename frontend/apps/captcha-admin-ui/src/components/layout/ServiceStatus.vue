<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { RefreshCw } from 'lucide-vue-next'
import { useOverviewStore } from '@/stores/overview'
import { formatAgo, formatDateTime, formatTime, formatUptime } from '@/utils/format'

const { data, loading, refreshing, error, lastUpdatedAt, refresh } = useOverviewStore()

const STALE_AFTER_MS = 120_000
const now = ref(Date.now())
const clock = setInterval(() => {
  now.value = Date.now()
}, 15_000)
onBeforeUnmount(() => clearInterval(clock))

const status = computed(() => {
  if (data.value) {
    return data.value.redis === 'UP'
      ? { kind: 'up', label: '服务正常', pulse: true }
      : { kind: 'warn', label: 'Redis 异常', pulse: false }
  }
  if (error.value) return { kind: 'down', label: '服务不可达', pulse: false }
  return { kind: 'neutral', label: '检测中…', pulse: false }
})

const detail = computed(() => {
  if (data.value) return `v${data.value.version} · Redis ${data.value.redis}`
  if (error.value) return '无法连接管理服务'
  return loading.value ? '正在读取服务状态' : '状态未知'
})

const isStale = computed(
  () => lastUpdatedAt.value !== null && now.value - lastUpdatedAt.value > STALE_AFTER_MS,
)

const updatedText = computed(() => {
  if (loading.value && !data.value) return '同步中…'
  return formatAgo(lastUpdatedAt.value, now.value)
})

const titleText = computed(() => {
  if (!data.value) return error.value ? '服务状态获取失败，可点击刷新重试' : '正在获取服务状态'
  return [
    `版本 ${data.value.version}`,
    `启动于 ${formatDateTime(data.value.startedAt)}`,
    `运行 ${formatUptime(data.value.uptimeSeconds)}`,
    `服务端时间 ${formatDateTime(data.value.serverTime)}`,
    `最近同步 ${formatTime(lastUpdatedAt.value)}`,
  ].join('\n')
})

function onRefresh(): void {
  void refresh()
}
</script>

<template>
  <div class="service-status" :title="titleText">
    <span class="ui-badge" :class="`ui-badge--${status.kind}`">
      <span
        class="ui-dot"
        :class="{ 'ui-dot--pulse': status.pulse }"
        aria-hidden="true"
      />
      {{ status.label }}
    </span>
    <span class="service-status__text">
      <span class="service-status__detail">{{ detail }}</span>
      <span class="service-status__updated" :class="{ 'service-status__updated--stale': isStale }">
        {{ updatedText }}<template v-if="isStale">（可能已过期）</template>
      </span>
    </span>
    <button
      type="button"
      class="ui-btn ui-btn--ghost ui-btn--icon ui-btn--sm"
      :disabled="refreshing"
      aria-label="刷新服务状态"
      title="刷新服务状态"
      @click="onRefresh"
    >
      <RefreshCw :size="15" :class="{ spin: refreshing }" aria-hidden="true" />
    </button>
  </div>
</template>

<style scoped>
.service-status {
  display: inline-flex;
  align-items: center;
  gap: var(--space-sm);
  min-width: 0;
}

.service-status__text {
  display: flex;
  flex-direction: column;
  line-height: 1.25;
  min-width: 0;
}

.service-status__detail {
  font-family: var(--font-mono);
  font-size: var(--text-xs);
  color: var(--color-foreground);
  white-space: nowrap;
}

.service-status__updated {
  font-size: 11px;
  color: var(--color-muted-foreground);
  white-space: nowrap;
}

.service-status__updated--stale {
  color: var(--status-warn);
}

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 1100px) {
  .service-status__text {
    display: none;
  }
}
</style>
