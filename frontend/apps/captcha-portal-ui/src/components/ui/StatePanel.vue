<script setup lang="ts">
import { computed } from 'vue'
import { LoaderCircle } from 'lucide-vue-next'

const props = withDefaults(
  defineProps<{
    loading?: boolean
    error?: string
    empty?: boolean
    emptyTitle?: string
    emptyDesc?: string
    minHeight?: string
  }>(),
  {
    loading: false,
    error: '',
    empty: false,
    emptyTitle: '暂无数据',
    emptyDesc: '',
    minHeight: '180px',
  },
)

const emit = defineEmits<{ retry: [] }>()

const showError = computed(() => Boolean(props.error))
</script>

<template>
  <div class="state-panel" :style="{ minHeight }">
    <div v-if="loading" class="state-panel__loading" role="status" aria-live="polite">
      <LoaderCircle :size="22" class="state-panel__spin" aria-hidden="true" />
      <span>加载中…</span>
    </div>

    <div v-else-if="showError" class="state-panel__error" role="alert">
      <p class="state-panel__error-title">加载失败</p>
      <p class="state-panel__error-text">{{ error }}</p>
      <button type="button" class="ui-btn ui-btn--secondary ui-btn--sm" @click="emit('retry')">重试</button>
    </div>

    <div v-else-if="empty" class="ui-empty">
      <div class="ui-empty__icon" aria-hidden="true">
        <slot name="empty-icon" />
      </div>
      <p class="ui-empty__title">{{ emptyTitle }}</p>
      <p v-if="emptyDesc" class="ui-empty__desc">{{ emptyDesc }}</p>
      <slot name="empty-action" />
    </div>

    <slot v-else />
  </div>
</template>

<style scoped>
.state-panel {
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.state-panel__loading {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--space-sm);
  padding: var(--space-2xl);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
}

.state-panel__spin {
  animation: state-spin 0.9s linear infinite;
  color: var(--brand-500);
}

@keyframes state-spin {
  to {
    transform: rotate(360deg);
  }
}

.state-panel__error {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--space-sm);
  padding: var(--space-2xl) var(--space-lg);
  text-align: center;
}

.state-panel__error-title {
  font-weight: 600;
  color: var(--color-danger);
}

.state-panel__error-text {
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  max-width: 46ch;
}
</style>
