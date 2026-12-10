<script setup lang="ts">
import { computed } from 'vue'
import { ChevronLeft, ChevronRight } from 'lucide-vue-next'

/**
 * 列表分页条：页码窗口 + 上一页/下一页 + 每页条数。
 * 仅负责展示与派发事件，页码/数据请求由页面控制（与 /users、/audit 契约一致）。
 */
const props = withDefaults(
  defineProps<{
    page: number
    size: number
    total: number
    sizeOptions?: number[]
    disabled?: boolean
  }>(),
  { sizeOptions: () => [10, 20, 50, 100], disabled: false },
)

const emit = defineEmits<{ 'update:page': [page: number]; 'update:size': [size: number] }>()

const totalPages = computed(() => Math.max(1, Math.ceil(props.total / Math.max(1, props.size))))
const currentPage = computed(() => Math.min(Math.max(1, props.page), totalPages.value))

type PageItem = number | 'ellipsis-start' | 'ellipsis-end'

const pageItems = computed<PageItem[]>(() => {
  const total = totalPages.value
  const current = currentPage.value
  if (total <= 7) {
    return Array.from({ length: total }, (_, index) => index + 1)
  }
  const items: PageItem[] = [1]
  const start = Math.max(2, current - 1)
  const end = Math.min(total - 1, current + 1)
  if (start > 2) items.push('ellipsis-start')
  for (let page = start; page <= end; page += 1) items.push(page)
  if (end < total - 1) items.push('ellipsis-end')
  items.push(total)
  return items
})

function goTo(page: number): void {
  if (props.disabled) return
  const next = Math.min(Math.max(1, page), totalPages.value)
  if (next !== currentPage.value) emit('update:page', next)
}

function changeSize(event: Event): void {
  const value = Number((event.target as HTMLSelectElement).value)
  if (!Number.isFinite(value) || value <= 0 || value === props.size) return
  emit('update:size', value)
}
</script>

<template>
  <nav v-if="total > 0" class="ui-pagination" aria-label="分页">
    <span class="ui-pagination__info">
      共 <span class="mono">{{ total }}</span> 条 · 第
      <span class="mono">{{ currentPage }}</span> / <span class="mono">{{ totalPages }}</span> 页
    </span>

    <div class="ui-pagination__controls">
      <label class="ui-pagination__size">
        <span class="sr-only">每页条数</span>
        <select
          class="ui-select ui-pagination__select"
          :value="size"
          :disabled="disabled"
          @change="changeSize"
        >
          <option v-for="option in sizeOptions" :key="option" :value="option">{{ option }} 条/页</option>
        </select>
      </label>

      <div class="ui-pagination__pages">
        <button
          type="button"
          class="ui-page-btn ui-page-btn--icon"
          :disabled="disabled || currentPage <= 1"
          aria-label="上一页"
          @click="goTo(currentPage - 1)"
        >
          <ChevronLeft :size="15" aria-hidden="true" />
        </button>

        <template v-for="(item, index) in pageItems" :key="typeof item === 'number' ? item : `${item}-${index}`">
          <span v-if="item === 'ellipsis-start' || item === 'ellipsis-end'" class="ui-pagination__ellipsis" aria-hidden="true">
            …
          </span>
          <button
            v-else
            type="button"
            class="ui-page-btn"
            :class="{ 'ui-page-btn--active': item === currentPage }"
            :disabled="disabled"
            :aria-current="item === currentPage ? 'page' : undefined"
            :aria-label="`第 ${item} 页`"
            @click="goTo(item)"
          >
            {{ item }}
          </button>
        </template>

        <button
          type="button"
          class="ui-page-btn ui-page-btn--icon"
          :disabled="disabled || currentPage >= totalPages"
          aria-label="下一页"
          @click="goTo(currentPage + 1)"
        >
          <ChevronRight :size="15" aria-hidden="true" />
        </button>
      </div>
    </div>
  </nav>
</template>

<style scoped>
.ui-pagination {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-sm) var(--space-md);
  padding-top: var(--space-md);
  border-top: 1px solid var(--color-border);
  margin-top: var(--space-md);
}

.ui-pagination__info {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.ui-pagination__controls {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-sm);
}

.ui-pagination__size {
  display: inline-flex;
}

.ui-pagination__select {
  width: auto;
  min-height: 32px;
  padding-top: 2px;
  padding-bottom: 2px;
  font-size: var(--text-xs);
}

.ui-pagination__pages {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 2px;
}

.ui-page-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 32px;
  min-height: 32px;
  padding: 4px 8px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--color-muted-foreground);
  font-family: var(--font-mono);
  font-size: var(--text-xs);
  transition: background-color var(--duration-fast) var(--ease-standard),
    border-color var(--duration-fast) var(--ease-standard),
    color var(--duration-fast) var(--ease-standard);
}

.ui-page-btn:hover:not(:disabled) {
  background: var(--color-muted);
  color: var(--color-foreground);
}

.ui-page-btn--active {
  border-color: var(--status-up-border);
  background: var(--status-up-bg);
  color: var(--status-up);
  font-weight: 600;
}

.ui-page-btn--icon {
  padding: 4px;
}

.ui-page-btn:disabled {
  opacity: 0.45;
}

.ui-pagination__ellipsis {
  min-width: 20px;
  color: var(--color-muted-foreground);
  text-align: center;
}

@media (max-width: 560px) {
  .ui-pagination {
    justify-content: flex-start;
  }

  .ui-pagination__controls {
    width: 100%;
    justify-content: space-between;
  }
}
</style>
