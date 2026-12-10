<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'
import { Check, ClipboardCopy } from 'lucide-vue-next'
import { copyText } from '@/utils/clipboard'

const props = withDefaults(
  defineProps<{
    code: string
    label?: string
    language?: string
  }>(),
  { label: '', language: 'text' },
)

const copied = ref(false)
const failed = ref(false)
let timer: ReturnType<typeof setTimeout> | null = null

async function copy(): Promise<void> {
  const ok = await copyText(props.code)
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
  <div class="code-block">
    <div class="code-block__toolbar">
      <span class="code-block__label">{{ label || language }}</span>
      <button
        type="button"
        class="code-block__copy"
        :aria-label="copied ? '已复制代码' : '复制代码'"
        @click="copy"
      >
        <Check v-if="copied" :size="14" aria-hidden="true" />
        <ClipboardCopy v-else :size="14" aria-hidden="true" />
        <span>{{ copied ? '已复制' : failed ? '复制失败' : '复制' }}</span>
      </button>
    </div>
    <pre :data-language="language"><code>{{ code }}</code></pre>
  </div>
</template>

<style scoped>
.code-block__toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-md);
  padding: 8px var(--space-md);
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
  background: rgba(255, 255, 255, 0.03);
}

.code-block__label {
  font-family: var(--font-mono);
  font-size: 0.6875rem;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  color: #9aa2c8;
}

.code-block__copy {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  border: 1px solid rgba(255, 255, 255, 0.16);
  border-radius: var(--radius-xs);
  padding: 4px 10px;
  background: transparent;
  color: #c7cced;
  font-size: 0.75rem;
  cursor: pointer;
  transition:
    background-color var(--duration-fast) var(--ease-standard),
    color var(--duration-fast) var(--ease-standard);
}

.code-block__copy:hover {
  background: rgba(255, 255, 255, 0.08);
  color: #fff;
}
</style>
