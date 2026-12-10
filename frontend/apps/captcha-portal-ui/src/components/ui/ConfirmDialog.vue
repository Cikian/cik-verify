<script setup lang="ts">
import { computed } from 'vue'
import { LoaderCircle, TriangleAlert } from 'lucide-vue-next'
import BaseModal from './BaseModal.vue'

const props = withDefaults(
  defineProps<{
    open: boolean
    title: string
    description?: string
    confirmText?: string
    cancelText?: string
    tone?: 'primary' | 'warning' | 'danger'
    busy?: boolean
    /** 额外醒目标题（如“此操作不可撤销”） */
    warning?: string
  }>(),
  {
    description: '',
    confirmText: '确认',
    cancelText: '取消',
    tone: 'primary',
    busy: false,
    warning: '',
  },
)

const emit = defineEmits<{ confirm: []; cancel: [] }>()

const confirmClass = computed(() => {
  if (props.tone === 'danger') return 'ui-btn--danger'
  if (props.tone === 'warning') return 'ui-btn--secondary'
  return 'ui-btn--primary'
})

function handleCancel(): void {
  if (props.busy) return
  emit('cancel')
}
</script>

<template>
  <BaseModal
    :open="open"
    :title="title"
    :description="description"
    size="sm"
    :closable="!busy"
    @close="handleCancel"
  >
    <div class="confirm">
      <div v-if="warning" class="ui-notice" :class="tone === 'danger' ? 'ui-notice--danger' : 'ui-notice--warning'">
        <TriangleAlert :size="18" aria-hidden="true" />
        <p class="ui-notice__title">{{ warning }}</p>
      </div>
      <slot />
    </div>

    <template #footer>
      <button type="button" class="ui-btn ui-btn--ghost" :disabled="busy" @click="handleCancel">
        {{ cancelText }}
      </button>
      <button type="button" class="ui-btn" :class="confirmClass" :disabled="busy" @click="emit('confirm')">
        <LoaderCircle v-if="busy" :size="16" class="spin" aria-hidden="true" />
        {{ busy ? '处理中…' : confirmText }}
      </button>
    </template>
  </BaseModal>
</template>

<style scoped>
.confirm {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
  font-size: var(--text-sm);
  color: var(--color-text-secondary);
}

.spin {
  animation: spin 0.9s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
