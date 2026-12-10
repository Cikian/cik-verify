<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { AppWindow, BarChart3, CalendarDays, Plus } from 'lucide-vue-next'
import StatePanel from '@/components/ui/StatePanel.vue'
import Pager from '@/components/ui/Pager.vue'
import UsageChart from '@/components/ui/UsageChart.vue'
import { toErrorDisplay } from '@/api/errors'
import { fetchApps, fetchUsage } from '@/api/portal'
import type { PortalApp, UsageItem } from '@/api/types'
import { addDays, daysInclusive, formatDate, formatNumber, toDateInputValue, todayDateInputValue } from '@/utils/format'

type PresetDays = 7 | 14 | 30

const apps = ref<PortalApp[]>([])
const appsLoading = ref(true)
const appsError = ref('')

const selectedId = ref('')
const from = ref(toDateInputValue(addDays(new Date(), -13)))
const to = ref(todayDateInputValue())
const preset = ref<PresetDays | null>(14)

const items = ref<UsageItem[]>([])
const loading = ref(false)
const error = ref('')

const selectedApp = computed(() => apps.value.find((app) => app.appId === selectedId.value) ?? null)

const totals = computed(() => {
  let challenge = 0
  let verify = 0
  for (const item of items.value) {
    challenge += item.challenge
    verify += item.verify
  }
  const days = items.value.length || 1
  return {
    challenge,
    verify,
    avgChallenge: Math.round(challenge / days),
    ratio: challenge > 0 ? Math.round((verify / challenge) * 100) : 0,
  }
})

const sortedItems = computed(() => [...items.value].reverse())

/* ---- 每日明细分页（客户端，最多 31 天） ---- */
const page = ref(1)
const pageSize = ref(10)
const pagedItems = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return sortedItems.value.slice(start, start + pageSize.value)
})
watch(
  () => items.value.length,
  () => {
    page.value = 1
  },
)
function changePage(next: number): void {
  page.value = next
}
function changePageSize(next: number): void {
  pageSize.value = next
  page.value = 1
}

const rangeLabel = computed(() => `${formatDate(from.value)} - ${formatDate(to.value)}`)

const rangeInvalid = computed(() => {
  const days = daysInclusive(from.value, to.value)
  if (days <= 0) return '结束日期不能早于开始日期。'
  if (days > 31) return '查询跨度最大 31 天，请缩小时间范围。'
  return ''
})

let syncingPreset = false

function setPreset(days: PresetDays): void {
  syncingPreset = true
  preset.value = days
  const end = new Date()
  const start = addDays(end, -(days - 1))
  from.value = toDateInputValue(start)
  to.value = toDateInputValue(end)
  void nextTick(() => {
    syncingPreset = false
  })
  void loadUsage()
}

async function loadApps(): Promise<void> {
  appsLoading.value = true
  appsError.value = ''
  try {
    apps.value = await fetchApps()
    if (apps.value.length > 0 && !selectedId.value) {
      selectedId.value = apps.value[0].appId
    }
  } catch (err) {
    appsError.value = toErrorDisplay(err).message
  } finally {
    appsLoading.value = false
  }
}

async function loadUsage(): Promise<void> {
  if (!selectedId.value || rangeInvalid.value) {
    if (rangeInvalid.value) error.value = rangeInvalid.value
    return
  }
  loading.value = true
  error.value = ''
  try {
    const data = await fetchUsage(selectedId.value, from.value, to.value)
    items.value = data.items
  } catch (err) {
    error.value = toErrorDisplay(err).message
    items.value = []
  } finally {
    loading.value = false
  }
}

watch(selectedId, () => {
  if (selectedId.value) void loadUsage()
})

watch([from, to], () => {
  if (syncingPreset) return
  preset.value = null
})

onMounted(async () => {
  await loadApps()
})
</script>

<template>
  <div class="usage">
    <header class="usage__head">
      <div>
        <h2 class="usage__title">用量统计</h2>
        <p class="usage__desc">
          数据来自服务端按日计数的挑战 / 校验次数，缺失日期补 0；单次查询最大跨度 31 天。
        </p>
      </div>
      <RouterLink :to="{ name: 'apps' }" class="ui-btn ui-btn--secondary ui-btn--sm">
        <AppWindow :size="15" aria-hidden="true" />
        管理应用
      </RouterLink>
    </header>

    <StatePanel
      :loading="appsLoading"
      :error="appsError"
      :empty="!appsLoading && !appsError && apps.length === 0"
      empty-title="还没有可统计的应用"
      empty-desc="先创建一个应用，产生调用后即可在这里查看用量趋势。"
      min-height="220px"
      @retry="loadApps"
    >
      <template #empty-icon>
        <BarChart3 :size="24" aria-hidden="true" />
      </template>
      <template #empty-action>
        <RouterLink :to="{ name: 'apps', query: { create: '1' } }" class="ui-btn ui-btn--primary">
          <Plus :size="16" aria-hidden="true" />
          创建应用
        </RouterLink>
      </template>

      <template #default>
        <!-- 筛选 -->
        <section class="filters ui-card">
          <div class="filters__row">
            <div class="filters__field">
              <label for="usage-app" class="ui-label">应用</label>
              <select id="usage-app" v-model="selectedId" class="ui-select">
                <option v-for="app in apps" :key="app.appId" :value="app.appId">
                  {{ app.name }}（{{ app.appId }}）
                </option>
              </select>
            </div>

            <div class="filters__field filters__field--range">
              <span class="ui-label">快捷范围</span>
              <div class="filters__presets" role="group" aria-label="快捷时间范围">
                <button
                  v-for="days in ([7, 14, 30] as PresetDays[])"
                  :key="days"
                  type="button"
                  class="filters__preset"
                  :class="{ 'filters__preset--active': preset === days }"
                  :aria-pressed="preset === days"
                  @click="setPreset(days)"
                >
                  近 {{ days }} 天
                </button>
              </div>
            </div>

            <div class="filters__field filters__field--date">
              <label for="usage-from" class="ui-label">开始日期</label>
              <input id="usage-from" v-model="from" type="date" class="ui-input" max="9999-12-31" />
            </div>

            <div class="filters__field filters__field--date">
              <label for="usage-to" class="ui-label">结束日期</label>
              <input id="usage-to" v-model="to" type="date" class="ui-input" max="9999-12-31" />
            </div>

            <div class="filters__field filters__field--submit">
              <span class="ui-label">&nbsp;</span>
              <button
                type="button"
                class="ui-btn ui-btn--primary"
                :disabled="loading || Boolean(rangeInvalid)"
                @click="loadUsage"
              >
                查询用量
              </button>
            </div>
          </div>

          <p v-if="rangeInvalid" class="filters__error" role="alert">{{ rangeInvalid }}</p>
          <p v-else class="filters__hint">
            <CalendarDays :size="13" aria-hidden="true" />
            当前范围 {{ rangeLabel }}（{{ daysInclusive(from, to) }} 天）
          </p>
        </section>

        <!-- 汇总 -->
        <div class="usage__stats">
          <article class="usage-stat ui-card">
            <p class="usage-stat__label">挑战总数</p>
            <p class="usage-stat__value">{{ formatNumber(totals.challenge) }}</p>
            <p class="usage-stat__hint">challenge</p>
          </article>
          <article class="usage-stat ui-card">
            <p class="usage-stat__label">校验总数</p>
            <p class="usage-stat__value">{{ formatNumber(totals.verify) }}</p>
            <p class="usage-stat__hint">verify</p>
          </article>
          <article class="usage-stat ui-card">
            <p class="usage-stat__label">日均挑战</p>
            <p class="usage-stat__value">{{ formatNumber(totals.avgChallenge) }}</p>
            <p class="usage-stat__hint">按 {{ items.length }} 天计算</p>
          </article>
          <article class="usage-stat ui-card">
            <p class="usage-stat__label">校验 / 挑战</p>
            <p class="usage-stat__value">{{ totals.ratio }}<span class="usage-stat__unit">%</span></p>
            <p class="usage-stat__hint">包含重复尝试</p>
          </article>
        </div>

        <!-- 图表 -->
        <section class="usage__chart ui-card">
          <header class="usage__chart-head">
            <div>
              <h3 class="usage__chart-title">挑战与校验趋势</h3>
              <p class="usage__chart-desc">按日期展示每日调用次数</p>
            </div>
            <span v-if="selectedApp" class="ui-badge ui-badge--brand mono">
              {{ selectedApp.appId }}
            </span>
          </header>

          <div v-if="error" class="usage__error" role="alert">
            <p>{{ error }}</p>
            <button type="button" class="ui-btn ui-btn--secondary ui-btn--sm" @click="loadUsage">重试</button>
          </div>
          <div v-else-if="loading" class="usage__loading">正在加载用量数据…</div>
          <UsageChart v-else-if="items.length > 0" :items="items" :height="300" />
          <div v-else class="ui-empty">
            <div class="ui-empty__icon" aria-hidden="true"><BarChart3 :size="22" /></div>
            <p class="ui-empty__title">该时间范围内暂无用量</p>
            <p class="ui-empty__desc">应用产生调用后，这里会显示每日挑战与校验次数。</p>
          </div>
        </section>

        <!-- 明细表 -->
        <section class="usage__table ui-card">
          <header class="usage__chart-head">
            <div>
              <h3 class="usage__chart-title">每日明细</h3>
              <p class="usage__chart-desc">按日期倒序，缺失日期按 0 展示</p>
            </div>
          </header>

          <div v-if="items.length > 0" class="ui-table-wrap">
            <table class="ui-table">
              <thead>
                <tr>
                  <th scope="col">日期</th>
                  <th scope="col" class="num">挑战 challenge</th>
                  <th scope="col" class="num">校验 verify</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in pagedItems" :key="item.date">
                  <td class="mono">{{ item.date }}</td>
                  <td class="num">{{ formatNumber(item.challenge) }}</td>
                  <td class="num">{{ formatNumber(item.verify) }}</td>
                </tr>
              </tbody>
            </table>
          </div>

          <Pager
            v-if="items.length > 0"
            :page="page"
            :size="pageSize"
            :total="items.length"
            :disabled="loading"
            @update:page="changePage"
            @update:size="changePageSize"
          />
          <p v-else class="usage__table-empty">暂无可展示的明细数据。</p>
        </section>
      </template>
    </StatePanel>
  </div>
</template>

<style scoped>
.usage {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
}

.usage__head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
}

.usage__title {
  font-size: var(--text-2xl);
}

.usage__desc {
  margin-top: var(--space-xs);
  max-width: 72ch;
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.7;
}

.filters {
  padding: var(--space-lg);
}

.filters__row {
  display: grid;
  grid-template-columns: minmax(200px, 1.4fr) minmax(220px, 1.2fr) 160px 160px auto;
  gap: var(--space-md);
  align-items: end;
}

.filters__field {
  min-width: 0;
}

.filters__presets {
  display: inline-flex;
  gap: 2px;
  padding: 3px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-border);
  background: var(--color-surface-sunken);
}

.filters__preset {
  border: none;
  border-radius: var(--radius-xs);
  padding: 6px 10px;
  background: transparent;
  color: var(--color-text-muted);
  font-size: var(--text-xs);
  white-space: nowrap;
  cursor: pointer;
  transition:
    background-color var(--duration-fast) var(--ease-standard),
    color var(--duration-fast) var(--ease-standard);
}

.filters__preset:hover {
  color: var(--color-text);
}

.filters__preset--active {
  background: var(--color-surface);
  color: var(--brand-700);
  font-weight: 600;
  box-shadow: var(--shadow-xs);
}

.filters__hint {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-top: var(--space-sm);
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.filters__error {
  margin-top: var(--space-sm);
  color: var(--color-danger);
  font-size: var(--text-xs);
}

.usage__stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-md);
}

.usage-stat {
  padding: var(--space-lg);
}

.usage-stat__label {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.usage-stat__value {
  margin-top: 4px;
  font-family: var(--font-display);
  font-size: var(--text-2xl);
  font-weight: 700;
  line-height: 1.2;
  letter-spacing: -0.02em;
}

.usage-stat__unit {
  margin-left: 2px;
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  font-weight: 500;
}

.usage-stat__hint {
  margin-top: 2px;
  color: var(--color-text-subtle);
  font-size: 0.6875rem;
}

.usage__chart,
.usage__table {
  padding: var(--space-lg);
}

.usage__chart-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
  margin-bottom: var(--space-md);
}

.usage__chart-title {
  font-size: var(--text-md);
}

.usage__chart-desc {
  margin-top: 2px;
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.usage__error {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--space-sm);
  padding: var(--space-2xl) var(--space-lg);
  color: var(--color-danger);
  font-size: var(--text-sm);
  text-align: center;
}

.usage__loading {
  padding: var(--space-2xl);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  text-align: center;
}

.usage__table-empty {
  padding: var(--space-lg);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  text-align: center;
}

@media (max-width: 1200px) {
  .filters__row {
    grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  }
}

@media (max-width: 860px) {
  .usage__stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .filters__row {
    grid-template-columns: 1fr;
  }

  .usage__stats {
    grid-template-columns: 1fr;
  }
}
</style>
