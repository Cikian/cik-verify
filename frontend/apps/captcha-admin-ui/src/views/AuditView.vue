<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RefreshCw, RotateCcw, ScrollText, Search } from 'lucide-vue-next'
import EmptyState from '@/components/ui/EmptyState.vue'
import ErrorState from '@/components/ui/ErrorState.vue'
import SkeletonBlock from '@/components/ui/SkeletonBlock.vue'
import TablePagination from '@/components/ui/TablePagination.vue'
import { adminApi } from '@/api/admin'
import { toErrorDisplay } from '@/api/errors'
import {
  AUDIT_ACTION_OPTIONS,
  auditActionLabel,
  auditActorLabel,
  type AuditItem,
} from '@/api/types'
import { pushToast } from '@/stores/toast'
import {
  EMPTY_PLACEHOLDER,
  addDays,
  daysInclusive,
  formatDateTime,
  formatNumber,
  formatTime,
  parseDateInput,
  toDateInputValue,
  todayDateInputValue,
} from '@/utils/format'

const MAX_RANGE_DAYS = 90
const DEFAULT_RANGE_DAYS = 7

const items = ref<AuditItem[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const loading = ref(false)
const lastLoadedAt = ref<number | null>(null)

const action = ref('')
const keyword = ref('')
const from = ref('')
const to = ref('')
const filterError = ref('')

const errorTitle = ref('')
const errorMessage = ref('')
const errorHint = ref('')
const errorRetryable = ref(false)

let loadSequence = 0

const hasItems = computed(() => items.value.length > 0)
const hasFilters = computed(
  () => action.value !== '' || keyword.value.trim() !== '' || from.value !== '' || to.value !== '',
)
const listUnavailable = computed(() => Boolean(errorTitle.value) && !hasItems.value)
const lastLoadedText = computed(() =>
  lastLoadedAt.value ? formatTime(lastLoadedAt.value) : '尚未同步',
)

/** 内置动作选项 + 当前结果中出现过的扩展动作（服务端新增动作时仍可筛选） */
const actionOptions = computed(() => {
  const known = new Set(AUDIT_ACTION_OPTIONS.map((option) => option.value))
  const extras: Array<{ value: string; label: string }> = []
  for (const item of items.value) {
    if (known.has(item.action)) continue
    known.add(item.action)
    extras.push({ value: item.action, label: auditActionLabel(item) })
  }
  return [...AUDIT_ACTION_OPTIONS, ...extras]
})

function defaultRange(): { from: string; to: string } {
  const today = todayDateInputValue()
  const start = toDateInputValue(addDays(new Date(), -(DEFAULT_RANGE_DAYS - 1)))
  return { from: start, to: today }
}

function applyDefaultRange(): void {
  const range = defaultRange()
  from.value = range.from
  to.value = range.to
}

function clearError(): void {
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''
  errorRetryable.value = false
}

function validateRange(): string {
  if (!from.value && !to.value) return ''
  if (from.value) {
    const fromDate = parseDateInput(from.value)
    if (!fromDate) return '开始日期格式不正确，应为 YYYY-MM-DD。'
  }
  if (to.value) {
    const toDate = parseDateInput(to.value)
    if (!toDate) return '结束日期格式不正确，应为 YYYY-MM-DD。'
  }
  if (from.value && to.value) {
    if (from.value > to.value) return '开始日期不能晚于结束日期。'
    if (daysInclusive(from.value, to.value) > MAX_RANGE_DAYS) {
      return `日期跨度不能超过 ${MAX_RANGE_DAYS} 天。`
    }
  }
  return ''
}

async function loadAudit(options: { silent?: boolean } = {}): Promise<void> {
  const sequence = (loadSequence += 1)
  loading.value = true
  if (!options.silent) clearError()
  try {
    const result = await adminApi.listAudit({
      action: action.value,
      keyword: keyword.value.trim(),
      from: from.value,
      to: to.value,
      page: page.value,
      size: size.value,
    })
    if (sequence !== loadSequence) return
    items.value = result.items
    total.value = result.total
    lastLoadedAt.value = Date.now()
    clearError()
  } catch (cause) {
    if (sequence !== loadSequence) return
    const display = toErrorDisplay(cause)
    if (!options.silent) {
      errorTitle.value = display.title
      errorMessage.value = display.message
      errorHint.value = display.hint ?? ''
      errorRetryable.value = display.retryable
    } else {
      pushToast({ kind: 'error', title: display.title, message: display.message })
    }
  } finally {
    if (sequence === loadSequence) loading.value = false
  }
}

function applyFilters(): void {
  const message = validateRange()
  filterError.value = message
  if (message) return
  page.value = 1
  void loadAudit()
}

function resetFilters(): void {
  action.value = ''
  keyword.value = ''
  applyDefaultRange()
  filterError.value = ''
  page.value = 1
  void loadAudit()
}

function changePage(next: number): void {
  if (next === page.value) return
  page.value = next
  void loadAudit()
}

function changeSize(next: number): void {
  if (next === size.value) return
  size.value = next
  page.value = 1
  void loadAudit()
}

function detailText(item: AuditItem): string {
  return item.detail && item.detail.trim() ? item.detail : EMPTY_PLACEHOLDER
}

function targetText(item: AuditItem): string {
  return item.target && item.target.trim() ? item.target : EMPTY_PLACEHOLDER
}

onMounted(() => {
  applyDefaultRange()
  void loadAudit()
})
</script>

<template>
  <div class="page">
    <div class="page__head">
      <div>
        <h2 class="page__title">操作审计</h2>
        <p class="page__desc">
          按时间倒序记录客户门户与管理端的关键操作；支持动作、关键词（邮箱 / 目标 appId）与日期范围筛选，日期跨度最大
          {{ MAX_RANGE_DAYS }} 天。
          <span class="page__updated">最近同步 {{ lastLoadedText }}</span>
        </p>
      </div>
      <div class="page__head-actions">
        <span class="page__counts">共 {{ formatNumber(total) }} 条</span>
        <button
          type="button"
          class="ui-btn ui-btn--outline ui-btn--sm"
          :disabled="loading"
          @click="loadAudit()"
        >
          <RefreshCw :size="15" :class="{ spin: loading }" aria-hidden="true" />
          {{ loading ? '刷新中…' : '刷新列表' }}
        </button>
      </div>
    </div>

    <form class="ui-toolbar" role="search" @submit.prevent="applyFilters">
      <div class="ui-toolbar__field ui-toolbar__field--grow">
        <label class="ui-label" for="audit-filter-keyword">关键词</label>
        <input
          id="audit-filter-keyword"
          v-model="keyword"
          class="ui-input"
          type="search"
          autocomplete="off"
          placeholder="搜索邮箱 / 目标 appId，回车查询"
        />
      </div>

      <div class="ui-toolbar__field ui-toolbar__field--md">
        <label class="ui-label" for="audit-filter-action">动作</label>
        <select id="audit-filter-action" v-model="action" class="ui-select">
          <option value="">全部动作</option>
          <option v-for="option in actionOptions" :key="option.value" :value="option.value">
            {{ option.label }}（{{ option.value }}）
          </option>
        </select>
      </div>

      <div class="ui-toolbar__field ui-toolbar__field--sm">
        <label class="ui-label" for="audit-filter-from">开始日期</label>
        <input
          id="audit-filter-from"
          v-model="from"
          class="ui-input mono"
          type="date"
          :max="to || undefined"
          @input="filterError = ''"
        />
      </div>

      <div class="ui-toolbar__field ui-toolbar__field--sm">
        <label class="ui-label" for="audit-filter-to">结束日期</label>
        <input
          id="audit-filter-to"
          v-model="to"
          class="ui-input mono"
          type="date"
          :min="from || undefined"
          @input="filterError = ''"
        />
      </div>

      <div class="ui-toolbar__actions">
        <button type="submit" class="ui-btn ui-btn--primary ui-btn--sm" :disabled="loading">
          <Search :size="14" aria-hidden="true" />
          查询
        </button>
        <button type="button" class="ui-btn ui-btn--outline ui-btn--sm" :disabled="loading" @click="resetFilters">
          <RotateCcw :size="14" aria-hidden="true" />
          重置
        </button>
      </div>

      <p v-if="filterError" class="ui-toolbar__error" role="alert">{{ filterError }}</p>
      <p v-else class="ui-toolbar__hint">
        默认显示最近 {{ DEFAULT_RANGE_DAYS }} 天；关键词会匹配操作人邮箱与目标（appId）。
      </p>
    </form>

    <ErrorState
      v-if="errorTitle && !listUnavailable && hasItems"
      :title="errorTitle"
      :message="errorMessage"
      :hint="errorHint"
      :retryable="errorRetryable"
      :retrying="loading"
      @retry="loadAudit()"
    />

    <section class="ui-card" aria-labelledby="audit-table-title">
      <div class="ui-card__header">
        <div>
          <h3 id="audit-table-title" class="ui-card__title">审计日志</h3>
          <p class="ui-card__desc">
            动作中文名优先使用服务端 actionLabel，未知动作按本地映射兜底并原样展示编码。
          </p>
        </div>
      </div>

      <div class="ui-card__body">
        <div v-if="loading && !hasItems" class="table-skeleton" aria-busy="true" aria-label="审计日志加载中">
          <SkeletonBlock height="40px" />
          <SkeletonBlock v-for="index in 6" :key="index" height="52px" />
        </div>

        <ErrorState
          v-else-if="listUnavailable"
          :title="errorTitle"
          :message="errorMessage"
          :hint="errorHint"
          :retryable="errorRetryable"
          :retrying="loading"
          @retry="loadAudit()"
        />

        <EmptyState
          v-else-if="!hasItems"
          :title="hasFilters ? '当前筛选条件下没有审计记录' : '暂无审计记录'"
          :description="
            hasFilters
              ? '请调整动作、关键词或日期范围后重试（日期跨度最大 90 天）。'
              : '客户注册、登录、应用操作与管理端变更都会记录在审计日志中。'
          "
        >
          <button v-if="hasFilters" type="button" class="ui-btn ui-btn--outline ui-btn--sm" @click="resetFilters">
            <RotateCcw :size="14" aria-hidden="true" />
            清空筛选
          </button>
        </EmptyState>

        <template v-else>
          <div class="ui-table-wrap" :aria-busy="loading">
            <table class="ui-table audit-table">
              <caption class="sr-only">
                操作审计列表，包含时间、操作人、来源、动作、目标、IP 与详情
              </caption>
              <colgroup>
                <col class="audit-col--time" />
                <col class="audit-col--email" />
                <col class="audit-col--source" />
                <col class="audit-col--action" />
                <col class="audit-col--target" />
                <col class="audit-col--ip" />
                <col class="audit-col--detail" />
              </colgroup>
              <thead>
                <tr>
                  <th scope="col">时间</th>
                  <th scope="col">操作人</th>
                  <th scope="col">来源</th>
                  <th scope="col">动作</th>
                  <th scope="col">目标</th>
                  <th scope="col">IP</th>
                  <th scope="col">详情</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in items" :key="item.id">
                  <td class="mono when-cell">{{ formatDateTime(item.createdAt) }}</td>
                  <td class="mono email-cell">{{ item.email || EMPTY_PLACEHOLDER }}</td>
                  <td>
                    <span class="ui-badge" :class="item.actor === 'ADMIN' ? 'ui-badge--warn' : ''">
                      {{ auditActorLabel(item.actor) }}
                    </span>
                  </td>
                  <td>
                    <span class="action-cell">
                      <span class="action-cell__label">{{ auditActionLabel(item) }}</span>
                      <span class="action-cell__code mono">{{ item.action }}</span>
                    </span>
                  </td>
                  <td class="mono target-cell">{{ targetText(item) }}</td>
                  <td class="mono ip-cell">{{ item.ip || EMPTY_PLACEHOLDER }}</td>
                  <td class="detail-cell" :title="item.detail ?? undefined">{{ detailText(item) }}</td>
                </tr>
              </tbody>
            </table>
          </div>

          <TablePagination
            :page="page"
            :size="size"
            :total="total"
            :disabled="loading"
            @update:page="changePage"
            @update:size="changeSize"
          />
        </template>

        <p class="table-hint">
          <ScrollText :size="14" aria-hidden="true" />
          审计日志由服务端持久化，按创建时间倒序；详情内容可能为空（如登录类动作）。
        </p>
      </div>
    </section>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
}

.page__head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: var(--space-md);
}

.page__title {
  font-size: var(--text-2xl);
}

.page__desc {
  margin-top: var(--space-xs);
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
}

.page__updated {
  margin-left: var(--space-sm);
  font-family: var(--font-mono);
  font-size: var(--text-xs);
}

.page__head-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-sm);
}

.page__counts {
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
  margin-right: var(--space-xs);
}

.table-skeleton {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
}

.audit-table {
  table-layout: fixed;
  width: 100%;
  min-width: 0;
}

/* 列宽按比例分配，桌面端撑满卡片、不出现横向滚动条 */
.audit-col--time { width: 14%; }
.audit-col--email { width: 16%; }
.audit-col--source { width: 8%; }
.audit-col--action { width: 20%; }
.audit-col--target { width: 14%; }
.audit-col--ip { width: 11%; }
.audit-col--detail { width: 17%; }

.audit-table th,
.audit-table td {
  padding-left: 12px;
  padding-right: 12px;
  overflow-wrap: anywhere;
}

.when-cell {
  white-space: nowrap;
  font-size: var(--text-xs);
}

.email-cell {
  font-size: var(--text-xs);
  white-space: nowrap;
}

.action-cell {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.action-cell__label {
  font-size: var(--text-sm);
  white-space: nowrap;
}

.action-cell__code {
  color: var(--color-muted-foreground);
  font-size: 11px;
}

.target-cell {
  font-size: var(--text-xs);
  white-space: nowrap;
}

.ip-cell {
  font-size: var(--text-xs);
  white-space: nowrap;
}

.detail-cell {
  max-width: 260px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.table-hint {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  margin-top: var(--space-md);
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.table-hint svg {
  flex: none;
  margin-top: 2px;
}

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 1099.98px) {
  /* 窄屏保留横向滚动，避免多列被压得不可读 */
  .audit-table {
    min-width: 900px;
    table-layout: auto;
  }
}

@media (max-width: 720px) {
  .page__head {
    align-items: flex-start;
  }
}
</style>
