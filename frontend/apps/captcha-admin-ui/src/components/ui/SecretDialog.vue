<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Check, ClipboardCopy, ShieldAlert } from 'lucide-vue-next'
import BaseModal from './BaseModal.vue'
import { formatDateTime } from '@/utils/format'
import type { RotateSecretResult } from '@/api/types'

const props = withDefaults(
  defineProps<{
    open: boolean
    result: RotateSecretResult | null
    /** create：应用创建后的初始 secret；rotate：轮换后的新 secret */
    mode?: 'create' | 'rotate'
  }>(),
  { mode: 'rotate' },
)

const emit = defineEmits<{ close: [] }>()

const acknowledged = ref(false)
const copied = ref(false)
const copyError = ref('')

const isCreate = computed(() => props.mode === 'create')
const title = computed(() =>
  isCreate.value ? '应用创建成功 · 初始 Secret（仅此一次展示）' : '新的应用 Secret（仅此一次展示）',
)
const warningText = computed(() =>
  isCreate.value
    ? '管理端不提供 secret 查询接口，此响应是唯一一次明文返回；应用已创建并把该 secret 写入 MySQL，请立即保存。'
    : '管理端不提供 secret 查询接口，此响应是唯一一次明文返回；服务端已将新 secret 写入 MySQL 并立即生效。',
)

const secret = computed(() => props.result?.secret ?? '')
const copyStateText = computed(() => {
  if (copyError.value) return copyError.value
  if (copied.value) return '已复制到剪贴板'
  return ''
})

watch(
  () => props.open,
  (open) => {
    if (open) {
      acknowledged.value = false
      copied.value = false
      copyError.value = ''
    } else {
      // 关闭即清除组件内可能残留的敏感状态（secret 本身存放在父组件的 result 中，由父组件同步清空）
      copied.value = false
      copyError.value = ''
    }
  },
)

function legacyCopy(value: string): boolean {
  const textarea = document.createElement('textarea')
  textarea.value = value
  textarea.setAttribute('readonly', '')
  textarea.style.position = 'fixed'
  textarea.style.top = '-1000px'
  textarea.style.opacity = '0'
  document.body.appendChild(textarea)
  textarea.select()
  const ok = typeof document.execCommand === 'function' ? document.execCommand('copy') : false
  document.body.removeChild(textarea)
  return ok
}

async function copySecret(): Promise<void> {
  if (!secret.value) return
  copyError.value = ''
  try {
    if (navigator.clipboard?.writeText) {
      try {
        await navigator.clipboard.writeText(secret.value)
      } catch {
        // 部分浏览器 / 非安全上下文下 Clipboard API 会被拒绝，回退到选中复制
        if (!legacyCopy(secret.value)) throw new Error('clipboard unavailable')
      }
    } else if (!legacyCopy(secret.value)) {
      throw new Error('clipboard unavailable')
    }
    copied.value = true
  } catch {
    copied.value = false
    copyError.value = '复制失败：请手动选中 secret 后使用 Ctrl+C / ⌘C 复制。'
  }
}

function close(): void {
  if (!acknowledged.value) return
  emit('close')
}
</script>

<template>
  <BaseModal
    :open="open"
    :title="title"
    size="md"
    :closable="false"
  >
    <div class="secret-dialog">
      <div class="secret-dialog__warning" role="alert">
        <ShieldAlert :size="18" aria-hidden="true" />
        <div>
          <p class="secret-dialog__warning-title">关闭后无法再次查看</p>
          <p class="secret-dialog__warning-text">{{ warningText }}</p>
        </div>
      </div>

      <div class="secret-dialog__meta">
        <span>应用 <span class="mono">{{ result?.appId }}</span></span>
        <span v-if="result?.createdAt">
          {{ isCreate ? '创建于' : '生成于' }} {{ formatDateTime(result.createdAt) }}
        </span>
        <span v-if="result?.previousSecretExpiresAt">
          旧 secret 保留至 {{ formatDateTime(result.previousSecretExpiresAt) }}
        </span>
      </div>

      <div class="secret-dialog__secret-wrap">
        <code class="secret-dialog__secret">{{ secret || '—' }}</code>
        <button type="button" class="ui-btn ui-btn--outline ui-btn--sm" @click="copySecret">
          <Check v-if="copied" :size="14" aria-hidden="true" />
          <ClipboardCopy v-else :size="14" aria-hidden="true" />
          {{ copied ? '已复制' : '复制 Secret' }}
        </button>
      </div>
      <p class="secret-dialog__copy-state" role="status" aria-live="polite">{{ copyStateText }}</p>

      <div class="secret-dialog__notice">
        <p class="secret-dialog__notice-title">接下来需要你完成：</p>
        <ol v-if="isCreate" class="secret-dialog__steps">
          <li>应用已创建并写入服务端 MySQL，该初始 secret 立即生效。</li>
          <li>把该 secret 配置到调用方（下游 SDK 的 <code>app-secret</code>、环境变量或配置中心）。</li>
          <li>
            后续如需更换 secret，请使用「轮换 Secret」；轮换后旧 secret 会保留 7 天用于平滑切换。
          </li>
        </ol>
        <ol v-else class="secret-dialog__steps">
          <li>
            新 secret 已自动写入服务端 MySQL 并立即生效，无需手工修改 <code>apps.yml</code>，也无需点击「重载配置」。
          </li>
          <li>
            请在
            <strong v-if="result?.previousSecretExpiresAt">
              {{ formatDateTime(result.previousSecretExpiresAt) }}
            </strong>
            <strong v-else>7 天</strong>
            前，把新 secret 更新到所有调用方（下游 SDK 的 <code>app-secret</code>、环境变量或配置中心）。
          </li>
          <li>到期后旧 secret 自动失效；过渡期内新旧 secret 均可用于签名校验，请评估好切换窗口。</li>
        </ol>
      </div>

      <label class="secret-dialog__ack">
        <input v-model="acknowledged" type="checkbox" class="secret-dialog__checkbox" />
        <span>我已复制并妥善保存新 secret，并知晓关闭后无法再次查看。</span>
      </label>
    </div>

    <template #footer>
      <button
        type="button"
        class="ui-btn ui-btn--primary"
        :disabled="!acknowledged"
        :title="acknowledged ? undefined : '请先勾选确认，避免丢失 secret'"
        @click="close"
      >
        我已保存，关闭
      </button>
    </template>
  </BaseModal>
</template>

<style scoped>
.secret-dialog {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.secret-dialog__warning {
  display: flex;
  gap: var(--space-sm);
  padding: 12px var(--space-md);
  border: 1px solid var(--status-warn-border);
  background: var(--status-warn-bg);
  color: var(--status-warn);
  border-radius: var(--radius-md);
}

.secret-dialog__warning-title {
  font-weight: 600;
}

.secret-dialog__warning-text {
  color: var(--color-foreground);
  font-size: var(--text-sm);
  margin-top: 2px;
}

.secret-dialog__meta {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: var(--space-sm);
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
}

.secret-dialog__secret-wrap {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  flex-wrap: wrap;
  padding: var(--space-sm);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-muted-solid);
}

.secret-dialog__secret {
  flex: 1;
  min-width: 0;
  padding: var(--space-sm) var(--space-md);
  font-family: var(--font-mono);
  font-size: var(--text-sm);
  line-height: 1.7;
  word-break: break-all;
  user-select: all;
  background: var(--color-card-solid);
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-border);
}

.secret-dialog__copy-state {
  min-height: 1.2em;
  margin-top: calc(-1 * var(--space-sm));
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.secret-dialog__notice {
  padding: var(--space-md);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-muted);
  font-size: var(--text-sm);
}

.secret-dialog__notice-title {
  font-weight: 600;
}

.secret-dialog__steps {
  margin: var(--space-sm) 0 0;
  padding-left: 1.25em;
  display: flex;
  flex-direction: column;
  gap: var(--space-xs);
  color: var(--color-muted-foreground);
}

.secret-dialog__steps code {
  font-family: var(--font-mono);
  font-size: 0.92em;
  color: var(--color-foreground);
  overflow-wrap: anywhere;
}

.secret-dialog__ack {
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
  font-size: var(--text-sm);
  cursor: pointer;
}

.secret-dialog__checkbox {
  margin-top: 3px;
  width: 16px;
  height: 16px;
  accent-color: var(--color-accent-strong);
  flex: none;
  cursor: pointer;
}
</style>
