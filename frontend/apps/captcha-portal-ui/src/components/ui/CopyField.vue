<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'
import { Check, ClipboardCopy } from 'lucide-vue-next'
import { copyText } from '@/utils/clipboard'

const props = withDefaults(
  defineProps<{
    value: string
    label?: string
    hint?: string
    copyLabel?: string
    mono?: boolean
  }>(),
  { label: '', hint: '', copyLabel: '复制', mono: true },
)

const copied = ref(false)
const failed = ref(false)
let timer: ReturnType<typeof setTimeout> | null = null

async function copy(): Promise<void> {
  const ok = await copyText(props.value)
  copied.value = ok
  failed.value = !ok
  if (timer) clearTimeout(timer)
  timer = setTimeout(() => {
    copied.value = false
    failed.value = false
  }, 2200)
}

onBeforeUnmount(() => {
  if (timer) clearTimeout(timer)
})
</script>

<template>
  <div class="copy-field">
    <p v-if="label" class="copy-field__label">{{ label }}</p>
    <div class="copy-field__row">
      <code class="copy-field__value" :class="{ mono }">{{ value || '—' }}</code>
      <button
        type="button"
        class="ui-btn ui-btn--secondary ui-btn--sm copy-field__button"
        @click="copy"
      >
        <Check v-if="copied" :size="14" aria-hidden="true" />
        <ClipboardCopy v-else :size="14" aria-hidden="true" />
        {{ copied ? '已复制' : copyLabel }}
      </button>
    </div>
    <p v-if="hint" class="ui-hint">{{ hint }}</p>
  </div>
</template>

<style scoped>
.copy-field {
  min-width: 0;
}

.copy-field__label {
  font-size: var(--text-xs);
  color: var(--color-text-muted);
  margin-bottom: var(--space-xs);
}

.copy-field__row {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  min-width: 0;
}

.copy-field__value {
  flex: 1;
  min-width: 0;
  padding: 8px 12px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-border);
  background: var(--color-surface-sunken);
  color: var(--color-text);
  font-size: var(--text-sm);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  user-select: all;
}

.copy-field__value.mono {
  font-family: var(--font-mono);
}

.copy-field__button {
  flex: none;
}
</style>
