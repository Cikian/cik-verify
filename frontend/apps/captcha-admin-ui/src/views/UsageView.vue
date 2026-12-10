<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { BarChart3, CalendarRange, RefreshCw, Search } from 'lucide-vue-next'
import ErrorState from '@/components/ui/ErrorState.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import SkeletonBlock from '@/components/ui/SkeletonBlock.vue'
import TablePagination from '@/components/ui/TablePagination.vue'
import UsageChart from '@/components/ui/UsageChart.vue'
import { adminApi } from '@/api/admin'
import { isAdminApiError, toErrorDisplay, type ErrorDisplay } from '@/api/errors'
import { captchaTypeLabel, type AdminApp, type UsageResult } from '@/api/types'
import {
  addDays,
  daysInclusive,
  formatDate,
  formatNumber,
  formatTime,
  parseDateInput,
  todayDateInputValue,
  toDateInputValue,
} from '@/utils/format'

const MAX_SPAN_DAYS = 31
const DEFAULT_SPAN_DAYS = 7

const route = useRoute()
const router = useRouter()

const apps = ref<AdminApp[]>([])
const appsLoading = ref(false)
const appsErrorTitle = ref('')
const appsErrorMessage = ref('')

const selectedAppId = ref('')
const fromDate = ref(toDateInputValue(addDays(new Date(), -(DEFAULT_SPAN_DAYS - 1))))
const toDate = ref(todayDateInputValue())

const formError = ref('')
const result = ref<UsageResult | null>(null)
const loading = ref(false)
const queryError = ref<ErrorDisplay | null>(null)
const lastQueriedAt = ref<number | null>(null)
const hasQueried = ref(false)

/* ---- 每日明细分页（客户端，最多 31 天） ---- */
const usagePage = ref(1)
const usagePageSize = ref(10)
const pagedUsageItems = computed(() => {
  const items = result.value?.items ?? []
  const start = (usagePage.value - 1) * usagePageSize.value
  return items.slice(start, start + usagePageSize.value)
})
watch(
  () => result.value?.items.length,
  () => {
    usagePage.value = 1
  },
)
function changeUsagePage(next: number): void {
  usagePage.value = next
}
function changeUsagePageSize(next: number): void {
  usagePageSize.value = next
  usagePage.value = 1
}

const spanDays = computed(() => daysInclusive(fromDate.value, toDate.value))
const lastQueriedText = computed(() =>
  lastQueriedAt.value ? formatTime(lastQueriedAt.value) : '尚未查询',
)

const totals = computed(() => {
  const items = result.value?.items ?? []
  let challenge = 0
  let verify = 0
  for (const item of items) {
    challenge += item.challenge
    verify += item.verify
  }
  const days = items.length
  return {
    challenge,
    verify,
    days,
    averageChallenge: days > 0 ? Math.round(challenge / days) : 0,
    averageVerify: days > 0 ? Math.round(verify / days) : 0,
    allZero: challenge === 0 && verify === 0,
  }
})

const rangeLabel = computed(() => {
  if (!result.value || result.value.items.length === 0) return ''
  const items = result.value.items
  return `${formatDate(items[0].date)} 至 ${formatDate(items[items.length - 1].date)}`
})

function validateRange(): string {
  if (!fromDate.value || !toDate.value) return '请选择完整的起止日期。'
  const from = parseDateInput(fromDate.value)
  const to = parseDateInput(toDate.value)
  if (!from || !to) return '日期格式不合法，请使用日期选择器。'
  if (from.getTime() > to.getTime()) return '起始日期不能晚于结束日期。'
  const days = spanDays.value
  if (days > MAX_SPAN_DAYS) return `日期范围最大 ${MAX_SPAN_DAYS} 天，当前选择了 ${days} 天。`
  return ''
}

async function loadApps(): Promise<void> {
  appsLoading.value = true
  appsErrorTitle.value = ''
  appsErrorMessage.value = ''
  try {
    apps.value = await adminApi.listApps()
  } catch (cause) {
    const display = toErrorDisplay(cause)
    appsErrorTitle.value = display.title
    appsErrorMessage.value = display.message
  } finally {
    appsLoading.value = false
  }
}

function syncUrl(): void {
  void router.replace({
    name: 'usage',
    query: { app: selectedAppId.value, from: fromDate.value, to: toDate.value },
  })
}

async function runQuery(): Promise<void> {
  if (loading.value) return
  formError.value = ''
  queryError.value = null

  if (!selectedAppId.value) {
    formError.value = '请先选择应用。'
    return
  }
  const rangeError = validateRange()
  if (rangeError) {
    formError.value = rangeError
    return
  }

  loading.value = true
  hasQueried.value = true
  try {
    result.value = await adminApi.usage(selectedAppId.value, fromDate.value, toDate.value)
    lastQueriedAt.value = Date.now()
    syncUrl()
  } catch (cause) {
    if (isAdminApiError(cause) && cause.code === 403) {
      // 参数非法：以表单错误呈现更直接
      formError.value = cause.serverMessage || '查询参数非法，请检查日期范围。'
      result.value = null
    } else {
      queryError.value = toErrorDisplay(cause)
    }
  } finally {
    loading.value = false
  }
}

function applyQuickRange(days: number): void {
  toDate.value = todayDateInputValue()
  fromDate.value = toDateInputValue(addDays(new Date(), -(days - 1)))
  void runQuery()
}

function initFromRoute(): void {
  const appQuery = typeof route.query.app === 'string' ? route.query.app : ''
  const fromQuery = typeof route.query.from === 'string' ? route.query.from : ''
  const toQuery = typeof route.query.to === 'string' ? route.query.to : ''
  selectedAppId.value =
    apps.value.find((app) => app.appId === appQuery)?.appId ?? apps.value[0]?.appId ?? ''
  if (parseDateInput(fromQuery) && parseDateInput(toQuery)) {
    fromDate.value = fromQuery
    toDate.value = toQuery
  }
}

onMounted(async () => {
  await loadApps()
  if (apps.value.length === 0) return
  initFromRoute()
  if (selectedAppId.value) void runQuery()
})

watch(
  () => route.query.app,
  (appQuery) => {
    if (typeof appQuery !== 'string' || !appQuery) return
    if (appQuery === selectedAppId.value) return
    if (!apps.value.some((app) => app.appId === appQuery)) return
    selectedAppId.value = appQuery
    void runQuery()
  },
)
</script>

<template>
  <div class="page">
    <div class="page__head">
      <div>
        <h2 class="page__title">用量统计</h2>
        <p class="page__desc">
          数据来自 Redis 日计数器，缺失日期补 0；单次查询最长 {{ MAX_SPAN_DAYS }} 天。
          <span class="page__updated">最近查询 {{ lastQueriedText }}</span>
        </p>
      </div>
      <button
        type="button"
        class="ui-btn ui-btn--outline ui-btn--sm"
        :disabled="loading"
        @click="runQuery"
      >
        <RefreshCw :size="15" :class="{ spin: loading }" aria-hidden="true" />
        {{ loading ? '查询中…' : '刷新用量' }}
      </button>
    </div>

    <ErrorState
      v-if="appsErrorTitle"
      :title="appsErrorTitle"
      :message="appsErrorMessage"
      retryable
      :retrying="appsLoading"
      @retry="loadApps"
    />

    <template v-else-if="!appsLoading && apps.length === 0">
      <div class="ui-card">
        <EmptyState
          title="暂无可查询的应用"
          description="服务端 MySQL 中还没有应用，配置并重载后再来查看用量。"
        />
      </div>
    </template>

    <template v-else>
      <section class="ui-card filters" aria-labelledby="usage-filters-title">
        <div class="ui-card__header">
          <div>
            <h3 id="usage-filters-title" class="ui-card__title">查询条件</h3>
            <p class="ui-card__desc">选择应用与日期范围（包含首尾两天）</p>
          </div>
        </div>
        <form class="ui-card__body filters__form" @submit.prevent="runQuery">
          <div class="filters__field filters__field--app">
            <label class="ui-label" for="usage-app">应用</label>
            <select id="usage-app" v-model="selectedAppId" class="ui-select" :disabled="appsLoading">
              <option v-if="appsLoading" value="">加载应用中…</option>
              <option v-for="app in apps" :key="app.appId" :value="app.appId">
                {{ app.appId }} · {{ captchaTypeLabel(app.defaultType) }}{{ app.enabled ? '' : '（已停用）' }}
              </option>
            </select>
          </div>

          <div class="filters__field">
            <label class="ui-label" for="usage-from">起始日期</label>
            <input
              id="usage-from"
              v-model="fromDate"
              class="ui-input mono"
              type="date"
              :max="toDate || undefined"
              :disabled="loading"
              @change="formError = ''"
            />
          </div>

          <div class="filters__field">
            <label class="ui-label" for="usage-to">结束日期</label>
            <input
              id="usage-to"
              v-model="toDate"
              class="ui-input mono"
              type="date"
              :min="fromDate || undefined"
              :disabled="loading"
              @change="formError = ''"
            />
          </div>

          <div class="filters__actions">
            <button type="submit" class="ui-btn ui-btn--primary" :disabled="loading">
              <Search :size="15" aria-hidden="true" />
              {{ loading ? '查询中…' : '查询用量' }}
            </button>
          </div>

          <div class="filters__quick" role="group" aria-label="快捷日期范围">
            <CalendarRange :size="14" aria-hidden="true" />
            <span class="filters__quick-label">快捷范围</span>
            <button type="button" class="ui-btn ui-btn--ghost ui-btn--sm" @click="applyQuickRange(7)">
              近 7 天
            </button>
            <button type="button" class="ui-btn ui-btn--ghost ui-btn--sm" @click="applyQuickRange(14)">
              近 14 天
            </button>
            <button type="button" class="ui-btn ui-btn--ghost ui-btn--sm" @click="applyQuickRange(31)">
              近 31 天
            </button>
            <span class="filters__span" :class="{ 'filters__span--invalid': spanDays > MAX_SPAN_DAYS }">
              已选 {{ spanDays }} 天
            </span>
          </div>

          <p v-if="formError" class="filters__error" role="alert">{{ formError }}</p>
        </form>
      </section>

      <ErrorState
        v-if="queryError"
        :title="queryError.title"
        :message="queryError.message"
        :hint="queryError.hint ?? ''"
        :retryable="queryError.retryable"
        :retrying="loading"
        @retry="runQuery"
      />

      <div v-if="loading && !result" class="usage-skeleton" aria-busy="true" aria-label="用量数据加载中">
        <div class="summary-grid">
          <div v-for="index in 3" :key="index" class="ui-card summary-card">
            <SkeletonBlock width="50%" height="12px" />
            <SkeletonBlock width="70%" height="28px" />
          </div>
        </div>
        <div class="ui-card"><div class="ui-card__body"><SkeletonBlock height="240px" /></div></div>
      </div>

      <template v-else-if="result">
        <div v-if="result.items.length === 0" class="ui-card">
          <EmptyState
            title="该日期范围无用量记录"
            description="服务端日计数器中不存在所选区间的数据，请调整日期后重试。"
          />
        </div>

        <template v-else>
          <div class="summary-grid">
            <div class="ui-card summary-card">
              <p class="summary-card__label">挑战合计 · challenge</p>
              <p class="summary-card__value mono">{{ formatNumber(totals.challenge) }}</p>
              <p class="summary-card__sub">{{ result.appId }} · {{ spanDays }} 天</p>
            </div>
            <div class="ui-card summary-card">
              <p class="summary-card__label">校验合计 · verify</p>
              <p class="summary-card__value mono">{{ formatNumber(totals.verify) }}</p>
              <p class="summary-card__sub">
                日均 {{ formatNumber(totals.averageVerify) }} 次
              </p>
            </div>
            <div class="ui-card summary-card">
              <p class="summary-card__label">日均挑战</p>
              <p class="summary-card__value mono">{{ formatNumber(totals.averageChallenge) }}</p>
              <p class="summary-card__sub">区间 {{ rangeLabel }}</p>
            </div>
          </div>

          <p v-if="totals.allZero" class="usage-zero-note" role="status">
            所选区间内 challenge 与 verify 均为 0：可能尚未有业务流量，或 Redis 日计数器被清空。
          </p>

          <section class="ui-card" aria-labelledby="usage-chart-title">
            <div class="ui-card__header">
              <div>
                <h3 id="usage-chart-title" class="ui-card__title">每日趋势</h3>
                <p class="ui-card__desc">挑战与校验次数对比（柱状图，数值见下方表格）</p>
              </div>
            </div>
            <div class="ui-card__body">
              <UsageChart :items="result.items" />
            </div>
          </section>

          <section class="ui-card" aria-labelledby="usage-table-title">
            <div class="ui-card__header">
              <div>
                <h3 id="usage-table-title" class="ui-card__title">每日明细</h3>
                <p class="ui-card__desc">{{ rangeLabel }} · {{ result.items.length }} 天</p>
              </div>
            </div>
            <div class="ui-card__body">
              <div class="ui-table-wrap">
                <table class="ui-table usage-table">
                  <caption class="sr-only">每日 challenge 与 verify 次数明细</caption>
                  <thead>
                    <tr>
                      <th scope="col">日期</th>
                      <th scope="col" class="num">挑战 challenge</th>
                      <th scope="col" class="num">校验 verify</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="item in pagedUsageItems" :key="item.date">
                      <td class="mono">{{ formatDate(item.date) }}</td>
                      <td class="num">{{ formatNumber(item.challenge) }}</td>
                      <td class="num">{{ formatNumber(item.verify) }}</td>
                    </tr>
                  </tbody>
                  <tfoot>
                    <tr class="usage-table__total">
                      <th scope="row">合计</th>
                      <td class="num">{{ formatNumber(totals.challenge) }}</td>
                      <td class="num">{{ formatNumber(totals.verify) }}</td>
                    </tr>
                  </tfoot>
                </table>
              </div>

              <TablePagination
                v-if="result.items.length > 0"
                :page="usagePage"
                :size="usagePageSize"
                :total="result.items.length"
                :disabled="loading"
                @update:page="changeUsagePage"
                @update:size="changeUsagePageSize"
              />
            </div>
          </section>
        </template>
      </template>

      <div v-else-if="hasQueried && !loading" class="ui-card">
        <EmptyState title="暂无查询结果" description="调整应用或日期范围后重新查询。" />
      </div>
    </template>

    <p class="page__foot">
      <BarChart3 :size="14" aria-hidden="true" />
      查询命中 GET /admin/v1/apps/{appId}/usage?from=YYYY-MM-DD&amp;to=YYYY-MM-DD；最大跨度 {{ MAX_SPAN_DAYS }} 天。
    </p>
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

.page__foot {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.filters__form {
  display: grid;
  grid-template-columns: minmax(200px, 1.4fr) minmax(150px, 1fr) minmax(150px, 1fr) auto;
  gap: var(--space-md);
  align-items: end;
}

.filters__field--app {
  min-width: 0;
}

.filters__actions {
  padding-bottom: 1px;
}

.filters__quick {
  grid-column: 1 / -1;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-sm);
  padding-top: var(--space-sm);
  border-top: 1px dashed var(--color-border);
  color: var(--color-muted-foreground);
}

.filters__quick-label {
  font-size: var(--text-xs);
  margin-right: var(--space-xs);
}

.filters__span {
  margin-left: auto;
  font-family: var(--font-mono);
  font-size: var(--text-xs);
}

.filters__span--invalid {
  color: var(--status-down);
  font-weight: 600;
}

.filters__error {
  grid-column: 1 / -1;
  color: var(--status-down);
  font-size: var(--text-sm);
  padding: 8px 12px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--status-down-border);
  background: var(--status-down-bg);
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-md);
}

.summary-card {
  padding: var(--space-lg);
}

.summary-card__label {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.summary-card__value {
  margin-top: var(--space-xs);
  font-family: var(--font-display);
  font-size: var(--text-3xl);
  font-weight: 600;
  line-height: 1.15;
}

.summary-card__sub {
  margin-top: var(--space-xs);
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.usage-zero-note {
  padding: var(--space-sm) var(--space-md);
  border: 1px solid var(--status-warn-border);
  background: var(--status-warn-bg);
  color: var(--status-warn);
  border-radius: var(--radius-md);
  font-size: var(--text-sm);
}

.usage-skeleton {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.usage-table {
  min-width: 420px;
}

.usage-table tfoot th,
.usage-table tfoot td {
  border-top: 1px solid var(--color-border);
  border-bottom: none;
  font-weight: 600;
  background: var(--color-muted-solid);
}

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 1279.98px) {
  .filters__form {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .filters__actions {
    grid-column: 1 / -1;
  }
}

@media (max-width: 720px) {
  .summary-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .filters__form {
    grid-template-columns: minmax(0, 1fr);
  }

  .filters__span {
    margin-left: 0;
  }

  .page__head {
    align-items: flex-start;
  }
}
</style>
