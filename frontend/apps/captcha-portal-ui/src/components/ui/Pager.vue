<script setup lang="ts">
import { computed } from 'vue'
import { ChevronLeft, ChevronRight } from 'lucide-vue-next'

/**
 * 通用分页条：页面自己负责数据切片/请求，本组件只展示并派发页码与每页条数。
 */
const props = withDefaults(
  defineProps<{
    page: number
    size: number
    total: number
    sizeOptions?: number[]
    disabled?: boolean
  }>(),
  { sizeOptions: () => [10, 20, 50], disabled: false },
)

const emit = defineEmits<{ 'update:page': [page: number]; 'update:size': [size: number] }>()

const totalPages = computed(() => Math.max(1, Math.ceil(props.total / Math.max(1, props.size))))
const currentPage = computed(() => Math.min(Math.max(1, props.page), totalPages.value))

type PageItem = number | 'ellipsis-start' | 'ellipsis-end'

const pageItems = computed<PageItem[]>(() => {
  const total = totalPages.value
  const current = currentPage.value
  if (total <= 7) return Array.from({ length: total }, (_, index) => index + 1)
  if (current <= 4) return [1, 2, 3, 4, 5, 'ellipsis-end', total]
  if (current >= total - 3) {
    return [1, 'ellipsis-start', total - 4, total - 3, total - 2, total - 1, total]
  }
  return [1, 'ellipsis-start', current - 1, current, current + 1, 'ellipsis-end', total]
})

function go(next: number): void {
  if (props.disabled) return
  const target = Math.min(Math.max(1, next), totalPages.value)
  if (target !== currentPage.value) emit('update:page', target)
}

function onSizeChange(event: Event): void {
  const value = Number((event.target as HTMLSelectElement).value)
  if (Number.isFinite(value) && value > 0) emit('update:size', value)
}
</script>

<template>
  <nav class="pager" aria-label="列表分页">
    <p class="pager__summary">
      共 <strong>{{ total }}</strong> 条 · 第 {{ currentPage }} / {{ totalPages }} 页
    </p>

    <div class="pager__controls">
      <label class="pager__size">
        <span>每页</span>
        <select :value="size" :disabled="disabled" aria-label="每页条数" @change="onSizeChange">
          <option v-for="option in sizeOptions" :key="option" :value="option">{{ option }}</option>
        </select>
        <span>条</span>
      </label>

      <button
        type="button"
        class="pager__btn"
        :disabled="disabled || currentPage <= 1"
        aria-label="上一页"
        @click="go(currentPage - 1)"
      >
        <ChevronLeft :size="16" aria-hidden="true" />
      </button>

      <template v-for="item in pageItems" :key="String(item)">
        <span v-if="typeof item === 'string'" class="pager__ellipsis" aria-hidden="true">…</span>
        <button
          v-else
          type="button"
          class="pager__btn pager__btn--num"
          :class="{ 'pager__btn--active': item === currentPage }"
          :aria-current="item === currentPage ? 'page' : undefined"
          :disabled="disabled"
          @click="go(item)"
        >
          {{ item }}
        </button>
      </template>

      <button
        type="button"
        class="pager__btn"
        :disabled="disabled || currentPage >= totalPages"
        aria-label="下一页"
        @click="go(currentPage + 1)"
      >
        <ChevronRight :size="16" aria-hidden="true" />
      </button>
    </div>
  </nav>
</template>

<style scoped>
.pager {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-sm) var(--space-md);
  margin-top: var(--space-lg);
  padding-top: var(--space-md);
  border-top: 1px solid var(--color-border);
}

.pager__summary {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.pager__summary strong {
  color: var(--color-text);
}

.pager__controls {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.pager__size {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-right: var(--space-sm);
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.pager__size select {
  height: 30px;
  padding: 0 8px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-surface);
  color: var(--color-text);
  font: inherit;
  cursor: pointer;
}

.pager__btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 30px;
  height: 30px;
  padding: 0 8px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--color-text-muted);
  font-family: var(--font-mono);
  font-size: var(--text-xs);
  cursor: pointer;
  transition:
    background-color 150ms ease,
    border-color 150ms ease,
    color 150ms ease;
}

.pager__btn:hover:not(:disabled) {
  background: var(--color-surface-muted);
  color: var(--color-text);
}

.pager__btn--num {
  font-family: var(--font-sans);
}

.pager__btn--active {
  border-color: var(--brand-500);
  background: var(--brand-50);
  color: var(--brand-500);
  font-weight: 600;
}

.pager__btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.pager__ellipsis {
  min-width: 20px;
  color: var(--color-text-muted);
  text-align: center;
}
</style>
