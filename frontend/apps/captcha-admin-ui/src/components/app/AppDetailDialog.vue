<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import { Pencil, RefreshCw } from 'lucide-vue-next'
import BaseModal from '@/components/ui/BaseModal.vue'
import ErrorState from '@/components/ui/ErrorState.vue'
import SkeletonBlock from '@/components/ui/SkeletonBlock.vue'
import { adminApi } from '@/api/admin'
import { toErrorDisplay } from '@/api/errors'
import { captchaTypeLabel, appSourceLabel, type AdminApp } from '@/api/types'
import { formatDateTime, formatNumber } from '@/utils/format'

const props = defineProps<{
  open: boolean
  appId: string
}>()

const emit = defineEmits<{ close: []; edit: [app: AdminApp] }>()

const app = ref<AdminApp | null>(null)
const loading = ref(false)
const errorTitle = ref('')
const errorMessage = ref('')
const errorHint = ref('')
const errorRetryable = ref(false)

let loadSequence = 0

function clearError(): void {
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''
  errorRetryable.value = false
}

async function load(): Promise<void> {
  if (!props.appId) return
  const sequence = (loadSequence += 1)
  loading.value = true
  clearError()
  try {
    const result = await adminApi.getApp(props.appId)
    if (sequence !== loadSequence) return
    app.value = result
  } catch (cause) {
    if (sequence !== loadSequence) return
    app.value = null
    const display = toErrorDisplay(cause)
    errorTitle.value = display.title
    errorMessage.value = display.message
    errorHint.value = display.hint ?? ''
    errorRetryable.value = display.retryable
  } finally {
    if (sequence === loadSequence) loading.value = false
  }
}

watch(
  () => [props.open, props.appId] as const,
  ([open]) => {
    if (open) {
      app.value = null
      void load()
    } else {
      loadSequence += 1
      app.value = null
      clearError()
      loading.value = false
    }
  },
  { immediate: true },
)

onBeforeUnmount(() => {
  loadSequence += 1
})
</script>

<template>
  <BaseModal
    :open="open"
    :title="`应用详情 · ${appId}`"
    description="数据来自 GET /admin/v1/apps/{appId}；Secret 明文不会返回。"
    size="md"
    @close="emit('close')"
  >
    <div class="app-detail">
      <div v-if="loading" class="app-detail__loading" aria-busy="true" aria-label="应用详情加载中">
        <SkeletonBlock width="40%" height="14px" />
        <SkeletonBlock width="70%" height="20px" />
        <SkeletonBlock width="55%" height="14px" />
        <SkeletonBlock width="85%" height="14px" />
        <SkeletonBlock width="60%" height="14px" />
      </div>

      <ErrorState
        v-else-if="errorTitle"
        :title="errorTitle"
        :message="errorMessage"
        :hint="errorHint"
        :retryable="errorRetryable"
        :retrying="loading"
        @retry="load"
      />

      <template v-else-if="app">
        <dl class="app-detail__grid">
          <div>
            <dt>appId</dt>
            <dd class="mono">{{ app.appId }}</dd>
          </div>
          <div>
            <dt>应用名称</dt>
            <dd>{{ app.name || app.appId }}</dd>
          </div>
          <div>
            <dt>归属用户</dt>
            <dd>
              <span v-if="app.ownerEmail" class="mono">{{ app.ownerEmail }}</span>
              <span v-else-if="app.ownerUserId !== null">用户 #{{ app.ownerUserId }}</span>
              <span v-else class="app-detail__muted">管理端直接创建</span>
            </dd>
          </div>
          <div>
            <dt>来源</dt>
            <dd>{{ appSourceLabel(app.source) }}</dd>
          </div>
          <div>
            <dt>套餐</dt>
            <dd class="mono">{{ app.planCode || '未绑定' }}</dd>
          </div>
          <div>
            <dt>状态</dt>
            <dd>
              <span class="ui-badge" :class="app.enabled ? 'ui-badge--up' : 'ui-badge--down'">
                <span class="ui-dot" aria-hidden="true" />
                {{ app.enabled ? '启用' : '停用' }}
              </span>
            </dd>
          </div>
          <div class="app-detail__wide">
            <dt>允许类型</dt>
            <dd>
              <span class="app-detail__chips">
                <span v-for="type in app.allowedTypes" :key="type" class="app-detail__chip">
                  {{ captchaTypeLabel(type) }}<span class="mono"> · {{ type }}</span>
                </span>
              </span>
            </dd>
          </div>
          <div>
            <dt>默认类型</dt>
            <dd>{{ captchaTypeLabel(app.defaultType) }} <span class="mono">({{ app.defaultType }})</span></dd>
          </div>
          <div>
            <dt>Ticket TTL</dt>
            <dd class="mono">{{ app.ticketTtlSeconds }} 秒</dd>
          </div>
          <div>
            <dt>挑战 / 分钟</dt>
            <dd class="mono">{{ formatNumber(app.quotas.challengePerMinute) }}</dd>
          </div>
          <div>
            <dt>校验 / 分钟</dt>
            <dd class="mono">{{ formatNumber(app.quotas.verifyPerMinute) }}</dd>
          </div>
          <div>
            <dt>挑战 / 天</dt>
            <dd class="mono">{{ formatNumber(app.quotas.challengePerDay) }}</dd>
          </div>
          <div>
            <dt>Secret 状态</dt>
            <dd>
              <span class="ui-badge" :class="app.secretConfigured ? 'ui-badge--up' : 'ui-badge--warn'">
                {{ app.secretConfigured ? '已配置' : '未配置' }}
              </span>
            </dd>
          </div>
          <div>
            <dt>上一密钥到期</dt>
            <dd class="mono">
              {{ app.previousSecretActiveUntil ? formatDateTime(app.previousSecretActiveUntil) : '—' }}
            </dd>
          </div>
          <div class="app-detail__wide">
            <dt>允许的 IP / CIDR</dt>
            <dd>
              <template v-if="app.allowedIps.length > 0">
                <span class="app-detail__chips">
                  <span v-for="ip in app.allowedIps" :key="ip" class="app-detail__chip mono">{{ ip }}</span>
                </span>
              </template>
              <template v-else>不限制来源 IP</template>
            </dd>
          </div>
        </dl>

        <p class="app-detail__note">
          Secret 明文不可查询；如需更换请使用「轮换 Secret」，旧 secret 会保留 7 天。
        </p>
      </template>
    </div>

    <template #footer>
      <button type="button" class="ui-btn ui-btn--ghost" :disabled="loading" @click="load">
        <RefreshCw :size="14" :class="{ spin: loading }" aria-hidden="true" />
        刷新
      </button>
      <button type="button" class="ui-btn ui-btn--outline" @click="emit('close')">关闭</button>
      <button
        type="button"
        class="ui-btn ui-btn--primary"
        :disabled="!app || loading"
        @click="app && emit('edit', app)"
      >
        <Pencil :size="14" aria-hidden="true" />
        编辑
      </button>
    </template>
  </BaseModal>
</template>

<style scoped>
.app-detail {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.app-detail__loading {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
}

.app-detail__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-md) var(--space-lg);
  margin: 0;
}

.app-detail__grid > div {
  min-width: 0;
}

.app-detail__grid dt {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  margin-bottom: 2px;
}

.app-detail__grid dd {
  margin: 0;
  font-size: var(--text-sm);
  overflow-wrap: anywhere;
}

.app-detail__wide {
  grid-column: 1 / -1;
}

.app-detail__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.app-detail__chip {
  display: inline-flex;
  align-items: center;
  padding: 1px 8px;
  border-radius: var(--radius-pill);
  border: 1px solid var(--color-border);
  background: var(--color-muted-solid);
  font-size: var(--text-xs);
}

.app-detail__muted {
  color: var(--color-muted-foreground);
}

.app-detail__note {
  padding: var(--space-sm) var(--space-md);
  border-radius: var(--radius-md);
  background: var(--color-muted);
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 560px) {
  .app-detail__grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
