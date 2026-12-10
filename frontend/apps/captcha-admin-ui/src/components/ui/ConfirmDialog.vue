<script setup lang="ts">
import { Loader2 } from 'lucide-vue-next'
import BaseModal from './BaseModal.vue'

withDefaults(
  defineProps<{
    open: boolean
    title: string
    description?: string
    confirmLabel?: string
    cancelLabel?: string
    danger?: boolean
    loading?: boolean
    /** 额外禁用确认按钮（例如要求输入 appId 二次确认时） */
    confirmDisabled?: boolean
  }>(),
  {
    description: '',
    confirmLabel: '确认',
    cancelLabel: '取消',
    danger: false,
    loading: false,
    confirmDisabled: false,
  },
)

const emit = defineEmits<{ confirm: []; cancel: [] }>()
</script>

<template>
  <BaseModal
    :open="open"
    :title="title"
    :description="description"
    size="sm"
    :closable="!loading"
    @close="!loading && emit('cancel')"
  >
    <div v-if="$slots.default" class="confirm-body">
      <slot />
    </div>

    <template #footer>
      <button
        type="button"
        class="ui-btn ui-btn--outline"
        data-autofocus
        :disabled="loading"
        @click="emit('cancel')"
      >
        {{ cancelLabel }}
      </button>
      <button
        type="button"
        class="ui-btn"
        :class="danger ? 'ui-btn--danger' : 'ui-btn--primary'"
        :disabled="loading || confirmDisabled"
        @click="emit('confirm')"
      >
        <Loader2 v-if="loading" :size="15" class="spin" aria-hidden="true" />
        {{ loading ? '处理中…' : confirmLabel }}
      </button>
    </template>
  </BaseModal>
</template>

<style scoped>
.confirm-body {
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
}

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
