<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Check, ClipboardCopy, ShieldAlert } from 'lucide-vue-next'
import BaseModal from './BaseModal.vue'
import { copyText } from '@/utils/clipboard'
import { formatDateTime } from '@/utils/format'

const props = withDefaults(
  defineProps<{
    open: boolean
    secret: string
    appId: string
    /** create：创建应用后的初始 secret；rotate：轮换后的新 secret */
    mode?: 'create' | 'rotate'
    createdAt?: string
    previousSecretExpiresAt?: string
  }>(),
  { mode: 'create', createdAt: '', previousSecretExpiresAt: '' },
)

const emit = defineEmits<{ close: [] }>()

const acknowledged = ref(false)
const copied = ref(false)
const copyError = ref('')

const isCreate = computed(() => props.mode === 'create')
const title = computed(() =>
  isCreate.value ? '应用创建成功 · 初始 Secret' : '新的应用 Secret',
)
const warningText = computed(() =>
  isCreate.value
    ? '服务端只在创建响应中明文返回一次 appSecret，关闭后无法再次查看。请立即复制并保存到安全位置。'
    : '轮换后的新 secret 只在本响应中明文返回一次；旧 secret 将保留 7 天用于平滑切换。',
)
const previousExpiresText = computed(() =>
  props.previousSecretExpiresAt ? formatDateTime(props.previousSecretExpiresAt) : '',
)

watch(
  () => props.open,
  (open) => {
    if (open) {
      acknowledged.value = false
      copied.value = false
      copyError.value = ''
    } else {
      copied.value = false
      copyError.value = ''
    }
  },
)

async function copySecret(): Promise<void> {
  if (!props.secret) return
  copyError.value = ''
  const ok = await copyText(props.secret)
  copied.value = ok
  if (!ok) copyError.value = '复制失败，请手动选中 secret 后按 Ctrl+C / ⌘C 复制。'
}

function close(): void {
  if (!acknowledged.value) return
  emit('close')
}
</script>

<template>
  <BaseModal :open="open" :title="title" size="md" :closable="false">
    <div class="secret-dialog">
      <div class="ui-notice ui-notice--warning" role="alert">
        <ShieldAlert :size="18" aria-hidden="true" />
        <div>
          <p class="ui-notice__title">仅此一次展示，关闭后无法再次查看</p>
          <p class="ui-notice__text">{{ warningText }}</p>
        </div>
      </div>

      <div class="secret-dialog__meta">
        <span>
          应用 <span class="mono secret-dialog__meta-strong">{{ appId }}</span>
        </span>
        <span v-if="createdAt">{{ isCreate ? '创建于' : '生成于' }} {{ formatDateTime(createdAt) }}</span>
      </div>

      <div class="secret-dialog__secret-wrap">
        <code class="secret-dialog__secret">{{ secret || '—' }}</code>
        <button type="button" class="ui-btn ui-btn--secondary ui-btn--sm" @click="copySecret">
          <Check v-if="copied" :size="14" aria-hidden="true" />
          <ClipboardCopy v-else :size="14" aria-hidden="true" />
          {{ copied ? '已复制' : '复制 Secret' }}
        </button>
      </div>
      <p class="secret-dialog__copy-state" role="status" aria-live="polite">
        {{ copyError || (copied ? '已复制到剪贴板' : '') }}
      </p>

      <div class="secret-dialog__notice">
        <p class="secret-dialog__notice-title">接下来需要你完成：</p>
        <ol class="secret-dialog__steps">
          <li>
            把 secret 配置到你的后端（环境变量或配置中心），
            <strong>不要写入前端代码、Git 或浏览器</strong>。
          </li>
          <li v-if="isCreate">在「应用详情 → 接入代码」中复制服务端配置片段，替换 secret 占位符。</li>
          <li v-else>
            在
            <strong v-if="previousExpiresText">{{ previousExpiresText }}</strong>
            <strong v-else>7 天</strong>
            前把新 secret 更新到所有调用方；到期后旧 secret 自动失效。
          </li>
          <li>如怀疑泄露，可随时在「应用详情」再次轮换 secret。</li>
        </ol>
      </div>

      <label class="secret-dialog__ack">
        <input v-model="acknowledged" type="checkbox" />
        <span>我已复制并妥善保存 secret，知晓关闭后无法再次查看。</span>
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

.secret-dialog__meta {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: var(--space-sm);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
}

.secret-dialog__meta-strong {
  color: var(--color-text);
  font-weight: 600;
}

.secret-dialog__secret-wrap {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  flex-wrap: wrap;
  padding: var(--space-sm);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface-sunken);
}

.secret-dialog__secret {
  flex: 1;
  min-width: 0;
  padding: 10px var(--space-md);
  font-family: var(--font-mono);
  font-size: var(--text-sm);
  line-height: 1.7;
  word-break: break-all;
  user-select: all;
  background: var(--color-surface);
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-border);
}

.secret-dialog__copy-state {
  min-height: 1.2em;
  margin-top: calc(-1 * var(--space-sm));
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.secret-dialog__notice {
  padding: var(--space-md);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface-muted);
  font-size: var(--text-sm);
}

.secret-dialog__notice-title {
  font-weight: 600;
}

.secret-dialog__steps {
  margin: var(--space-sm) 0 0;
  padding-left: 1.25em;
  list-style: decimal;
  display: flex;
  flex-direction: column;
  gap: var(--space-xs);
  color: var(--color-text-muted);
}

.secret-dialog__steps code {
  font-family: var(--font-mono);
  font-size: 0.92em;
  color: var(--color-text);
}

.secret-dialog__ack {
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
  font-size: var(--text-sm);
  cursor: pointer;
}

.secret-dialog__ack input {
  margin-top: 3px;
  width: 16px;
  height: 16px;
  accent-color: var(--brand-500);
  flex: none;
  cursor: pointer;
}
</style>
