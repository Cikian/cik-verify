<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { AppWindow, LoaderCircle, Plus, ShieldAlert } from 'lucide-vue-next'
import BaseModal from '@/components/ui/BaseModal.vue'
import { validateAppName } from '@/utils/validation'

const props = withDefaults(
  defineProps<{
    open: boolean
    busy?: boolean
    error?: string
    appCount?: number
    maxApps?: number
  }>(),
  { busy: false, error: '', appCount: 0, maxApps: 1 },
)

const emit = defineEmits<{ close: []; create: [name: string] }>()

const name = ref('')
const nameError = ref('')

const limitReached = computed(() => props.appCount >= props.maxApps)

watch(
  () => props.open,
  (open) => {
    if (open) {
      name.value = ''
      nameError.value = ''
    }
  },
)

function submit(): void {
  if (props.busy) return
  const error = validateAppName(name.value)
  if (error) {
    nameError.value = error
    return
  }
  emit('create', name.value.trim())
}

function close(): void {
  if (props.busy) return
  emit('close')
}
</script>

<template>
  <BaseModal
    :open="open"
    title="创建应用"
    description="应用名称可以随时修改；appId 与 appSecret 由系统生成。"
    size="sm"
    :closable="!busy"
    @close="close"
  >
    <div class="create-app">
      <div v-if="limitReached" class="ui-notice ui-notice--warning" role="alert">
        <ShieldAlert :size="18" aria-hidden="true" />
        <div>
          <p class="ui-notice__title">已达到套餐应用上限</p>
          <p class="ui-notice__text">
            体验版最多创建 {{ maxApps }} 个应用。升级专业版可创建更多应用（即将上线），
            也可先删除不再使用的应用。
          </p>
        </div>
      </div>

      <div v-if="error" class="ui-notice ui-notice--danger" role="alert">
        <ShieldAlert :size="18" aria-hidden="true" />
        <p class="ui-notice__text">{{ error }}</p>
      </div>

      <form class="create-app__form" novalidate @submit.prevent="submit">
        <label for="create-app-name" class="ui-label">
          应用名称<span class="ui-required" aria-hidden="true">*</span>
        </label>
        <div class="create-app__input-row">
          <span class="create-app__input-icon" aria-hidden="true">
            <AppWindow :size="17" />
          </span>
          <input
            id="create-app-name"
            v-model="name"
            class="ui-input"
            :class="{ 'ui-input--invalid': nameError }"
            placeholder="例如：我的商城"
            maxlength="40"
            autocomplete="off"
            data-autofocus
            :aria-invalid="nameError ? 'true' : undefined"
          />
        </div>
        <p v-if="nameError" class="ui-field-error">{{ nameError }}</p>
        <p v-else class="ui-hint">1~40 个字符，支持中文、字母、数字、空格与 - _ .</p>
      </form>

      <div class="create-app__summary">
        <div>
          <p class="create-app__summary-label">应用数量</p>
          <p class="create-app__summary-value mono">{{ appCount }} / {{ maxApps }}</p>
        </div>
        <div>
          <p class="create-app__summary-label">创建后</p>
          <p class="create-app__summary-value">一次性展示 appSecret</p>
        </div>
      </div>
    </div>

    <template #footer>
      <button type="button" class="ui-btn ui-btn--ghost" :disabled="busy" @click="close">取消</button>
      <button type="button" class="ui-btn ui-btn--primary" :disabled="busy || limitReached" @click="submit">
        <LoaderCircle v-if="busy" :size="16" class="create-app__spin" aria-hidden="true" />
        <Plus v-else :size="16" aria-hidden="true" />
        {{ busy ? '创建中…' : '创建应用' }}
      </button>
    </template>
  </BaseModal>
</template>

<style scoped>
.create-app {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.create-app__form {
  display: flex;
  flex-direction: column;
}

.create-app__input-row {
  position: relative;
}

.create-app__input-icon {
  position: absolute;
  top: 50%;
  left: 12px;
  transform: translateY(-50%);
  color: var(--color-text-subtle);
  pointer-events: none;
}

.create-app__input-row .ui-input {
  padding-left: 38px;
}

.create-app__summary {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--space-sm);
  padding: var(--space-md);
  border-radius: var(--radius-md);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
}

.create-app__summary-label {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.create-app__summary-value {
  margin-top: 2px;
  font-size: var(--text-sm);
  font-weight: 600;
}

.create-app__spin {
  animation: create-app-spin 0.9s linear infinite;
}

@keyframes create-app-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .create-app__spin {
    animation: none;
  }
}
</style>
