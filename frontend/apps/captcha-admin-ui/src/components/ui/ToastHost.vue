<script setup lang="ts">
import { CircleAlert, CircleCheck, Info, TriangleAlert, X } from 'lucide-vue-next'
import { useToasts, type ToastKind } from '@/stores/toast'

const { items, dismissToast } = useToasts()

const iconMap = {
  success: CircleCheck,
  error: CircleAlert,
  warning: TriangleAlert,
  info: Info,
} as const

function iconFor(kind: ToastKind) {
  return iconMap[kind]
}
</script>

<template>
  <Teleport to="body">
    <div class="toast-region" aria-live="polite" aria-relevant="additions">
      <TransitionGroup name="toast" tag="div" class="toast-stack">
        <div
          v-for="toast in items"
          :key="toast.id"
          class="toast"
          :class="`toast--${toast.kind}`"
          :role="toast.kind === 'error' ? 'alert' : 'status'"
        >
          <component :is="iconFor(toast.kind)" :size="18" class="toast__icon" aria-hidden="true" />
          <div class="toast__content">
            <p class="toast__title">{{ toast.title }}</p>
            <p v-if="toast.message" class="toast__message">{{ toast.message }}</p>
          </div>
          <button
            type="button"
            class="toast__close"
            aria-label="关闭此提示"
            @click="dismissToast(toast.id)"
          >
            <X :size="16" aria-hidden="true" />
          </button>
        </div>
      </TransitionGroup>
    </div>
  </Teleport>
</template>

<style scoped>
.toast-region {
  position: fixed;
  right: var(--space-lg);
  bottom: var(--space-lg);
  z-index: var(--z-toast);
  display: flex;
  justify-content: flex-end;
  pointer-events: none;
}

.toast-stack {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
  width: min(380px, calc(100vw - 32px));
}

.toast {
  pointer-events: auto;
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
  padding: 12px var(--space-md);
  border-radius: var(--radius-md);
  border: 1px solid var(--color-border);
  background: var(--color-card-solid);
  box-shadow: var(--shadow-lg);
}

.toast__icon {
  flex: none;
  margin-top: 2px;
}

.toast--success .toast__icon {
  color: var(--status-up);
}

.toast--error .toast__icon {
  color: var(--status-down);
}

.toast--warning .toast__icon {
  color: var(--status-warn);
}

.toast--info .toast__icon {
  color: var(--color-info);
}

.toast__content {
  flex: 1;
  min-width: 0;
}

.toast__title {
  font-weight: 600;
  font-size: var(--text-sm);
}

.toast__message {
  margin-top: 2px;
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
  overflow-wrap: anywhere;
}

.toast__close {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  margin: -2px -6px 0 0;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--color-muted-foreground);
  cursor: pointer;
}

.toast__close:hover {
  background: var(--color-muted);
  color: var(--color-foreground);
}

.toast-enter-active,
.toast-leave-active {
  transition: opacity var(--duration-base) var(--ease-standard),
    transform var(--duration-base) var(--ease-standard);
}

.toast-enter-from,
.toast-leave-to {
  opacity: 0;
  transform: translateY(8px);
}

.toast-move {
  transition: transform var(--duration-base) var(--ease-standard);
}

@media (max-width: 640px) {
  .toast-region {
    right: var(--space-md);
    left: var(--space-md);
    bottom: var(--space-md);
  }
}
</style>
