<script setup lang="ts">
import { computed } from 'vue'
import { X } from 'lucide-vue-next'
import { useModal } from '@/composables/useModal'

const props = withDefaults(
  defineProps<{
    open: boolean
    title: string
    description?: string
    size?: 'sm' | 'md' | 'lg'
    closable?: boolean
  }>(),
  { size: 'md', closable: true, description: '' },
)

const emit = defineEmits<{ close: [] }>()

const closable = computed(() => props.closable)
const { panel, titleId, descriptionId } = useModal(
  computed(() => props.open),
  () => closable.value,
  () => emit('close'),
)

function handleBackdrop(): void {
  if (props.closable) emit('close')
}
</script>

<template>
  <Teleport to="body">
    <Transition name="modal">
      <div v-if="open" class="modal-overlay" @mousedown.self="handleBackdrop">
        <div
          ref="panel"
          class="modal-panel"
          :class="`modal-panel--${size}`"
          role="dialog"
          aria-modal="true"
          :aria-labelledby="titleId"
          :aria-describedby="description ? descriptionId : undefined"
          tabindex="-1"
        >
          <header class="modal-panel__header">
            <div class="modal-panel__heading">
              <h2 :id="titleId" class="modal-panel__title">{{ title }}</h2>
              <p v-if="description" :id="descriptionId" class="modal-panel__desc">{{ description }}</p>
            </div>
            <button
              v-if="closable"
              type="button"
              class="ui-btn ui-btn--ghost ui-btn--icon modal-panel__close"
              aria-label="关闭对话框"
              @click="emit('close')"
            >
              <X :size="18" aria-hidden="true" />
            </button>
          </header>

          <div class="modal-panel__body">
            <slot />
          </div>

          <footer v-if="$slots.footer" class="modal-panel__footer">
            <slot name="footer" />
          </footer>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.modal-overlay {
  position: fixed;
  inset: 0;
  z-index: var(--z-dialog);
  display: grid;
  place-items: center;
  padding: var(--space-lg);
  background: var(--color-overlay);
  -webkit-backdrop-filter: blur(4px);
  backdrop-filter: blur(4px);
  overscroll-behavior: contain;
}

.modal-panel {
  width: 100%;
  max-height: calc(100vh - 48px);
  overflow: hidden;
  background: var(--color-card-solid);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-xl), var(--glass-highlight);
  display: flex;
  flex-direction: column;
}

.modal-panel:focus {
  outline: none;
}

.modal-panel--sm {
  max-width: 440px;
}

.modal-panel--md {
  max-width: 560px;
}

.modal-panel--lg {
  max-width: 720px;
}

.modal-panel__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
  padding: var(--space-lg) var(--space-lg) 0;
  flex: none;
}

.modal-panel__title {
  font-size: var(--text-xl);
}

.modal-panel__desc {
  margin-top: var(--space-sm);
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
}

.modal-panel__close {
  margin: -4px -6px 0 0;
}

.modal-panel__body {
  padding: var(--space-lg);
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
}

.modal-panel__footer {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: var(--space-sm);
  padding: 0 var(--space-lg) var(--space-lg);
  flex: none;
}

.modal-enter-active,
.modal-leave-active {
  transition: opacity var(--duration-base) var(--ease-standard);
}

.modal-enter-active .modal-panel,
.modal-leave-active .modal-panel {
  transition: transform var(--duration-base) var(--ease-standard);
}

.modal-enter-from,
.modal-leave-to {
  opacity: 0;
}

.modal-enter-from .modal-panel,
.modal-leave-to .modal-panel {
  transform: translateY(8px) scale(0.99);
}

@media (max-width: 520px) {
  .modal-overlay {
    padding: var(--space-md);
    align-items: end;
  }

  .modal-panel {
    max-height: calc(100vh - 32px);
  }
}
</style>
