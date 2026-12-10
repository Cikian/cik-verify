<script setup lang="ts">
import { Inbox } from 'lucide-vue-next'

withDefaults(
  defineProps<{
    title: string
    description?: string
    compact?: boolean
  }>(),
  { description: '', compact: false },
)
</script>

<template>
  <div class="empty-state" :class="{ 'empty-state--compact': compact }">
    <Inbox :size="28" class="empty-state__icon" aria-hidden="true" />
    <div>
      <p class="empty-state__title">{{ title }}</p>
      <p v-if="description" class="empty-state__desc">{{ description }}</p>
      <div v-if="$slots.default" class="empty-state__action">
        <slot />
      </div>
    </div>
  </div>
</template>

<style scoped>
.empty-state {
  display: flex;
  align-items: flex-start;
  justify-content: center;
  gap: var(--space-md);
  padding: var(--space-2xl) var(--space-lg);
  text-align: left;
  color: var(--color-muted-foreground);
}

.empty-state--compact {
  padding: var(--space-lg);
}

.empty-state__icon {
  flex: none;
  margin-top: 2px;
  color: var(--color-border-strong);
}

.empty-state__title {
  color: var(--color-foreground);
  font-weight: 600;
}

.empty-state__desc {
  margin-top: var(--space-xs);
  font-size: var(--text-sm);
  max-width: 52ch;
}

.empty-state__action {
  margin-top: var(--space-md);
}
</style>
