<script setup lang="ts">
import { TriangleAlert, RotateCw } from 'lucide-vue-next'

withDefaults(
  defineProps<{
    title: string
    message?: string
    hint?: string
    retryable?: boolean
    retrying?: boolean
    retryLabel?: string
  }>(),
  {
    message: '',
    hint: '',
    retryable: false,
    retrying: false,
    retryLabel: '重试',
  },
)

const emit = defineEmits<{ retry: [] }>()
</script>

<template>
  <div class="error-state" role="alert">
    <TriangleAlert :size="22" class="error-state__icon" aria-hidden="true" />
    <div class="error-state__content">
      <p class="error-state__title">{{ title }}</p>
      <p v-if="message" class="error-state__message">{{ message }}</p>
      <p v-if="hint" class="error-state__hint">{{ hint }}</p>
    </div>
    <button
      v-if="retryable"
      type="button"
      class="ui-btn ui-btn--outline ui-btn--sm"
      :disabled="retrying"
      @click="emit('retry')"
    >
      <RotateCw :size="14" :class="{ spin: retrying }" aria-hidden="true" />
      {{ retrying ? '重试中…' : retryLabel }}
    </button>
  </div>
</template>

<style scoped>
.error-state {
  display: flex;
  align-items: flex-start;
  gap: var(--space-md);
  padding: var(--space-md) var(--space-lg);
  border: 1px solid var(--status-down-border);
  background: var(--status-down-bg);
  border-radius: var(--radius-md);
  color: var(--status-down);
}

.error-state__icon {
  flex: none;
  margin-top: 1px;
}

.error-state__content {
  flex: 1;
  min-width: 0;
}

.error-state__title {
  font-weight: 600;
}

.error-state__message {
  margin-top: 2px;
  color: var(--color-foreground);
  font-size: var(--text-sm);
  overflow-wrap: anywhere;
}

.error-state__hint {
  margin-top: var(--space-xs);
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
</style>
