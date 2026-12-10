<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  AppWindow,
  Database,
  Gauge,
  RefreshCw,
  Server,
  TriangleAlert,
} from 'lucide-vue-next'
import ErrorState from '@/components/ui/ErrorState.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import SkeletonBlock from '@/components/ui/SkeletonBlock.vue'
import { adminApi } from '@/api/admin'
import { isAdminApiError, toErrorDisplay } from '@/api/errors'
import type { AdminApp } from '@/api/types'
import { captchaTypeLabel } from '@/api/types'
import { useOverviewStore } from '@/stores/overview'
import { formatDate, formatDateTime, formatNumber, formatTime, formatUptime, EMPTY_PLACEHOLDER } from '@/utils/format'

const router = useRouter()
const { data, loading, refreshing, error, lastUpdatedAt, refresh } = useOverviewStore()

const apps = ref<AdminApp[]>([])
const appsLoading = ref(false)
const appsErrorTitle = ref('')
const appsErrorMessage = ref('')
const appsErrorHint = ref('')
const appsRetryable = ref(false)

const stats = computed(() => {
  const value = data.value
  const enabled = value?.enabledAppCount ?? 0
  const total = value?.appCount ?? 0
  const ratio = total > 0 ? Math.round((enabled / total) * 100) : 0
  return {
    appCount: total,
    enabled,
    disabled: Math.max(0, total - enabled),
    ratio,
    redisUp: value?.redis === 'UP',
    uptime: value ? formatUptime(value.uptimeSeconds) : EMPTY_PLACEHOLDER,
    startedAt: value ? formatDateTime(value.startedAt) : EMPTY_PLACEHOLDER,
    serverTime: value ? formatDateTime(value.serverTime) : EMPTY_PLACEHOLDER,
    version: value?.version ?? EMPTY_PLACEHOLDER,
  }
})

const errorDisplay = computed(() => (error.value ? toErrorDisplay(error.value) : null))
const staleData = computed(() => Boolean(errorDisplay.value) && Boolean(data.value))
const redisUnavailable = computed(() => data.value !== null && data.value.redis !== 'UP')
const updatedText = computed(() => (lastUpdatedAt.value ? formatTime(lastUpdatedAt.value) : '尚未同步'))
const recentApps = computed(() => apps.value.slice(0, 5))

async function loadApps(): Promise<void> {
  if (appsLoading.value) return
  appsLoading.value = true
  appsErrorTitle.value = ''
  appsErrorMessage.value = ''
  appsErrorHint.value = ''
  try {
    apps.value = await adminApi.listApps()
  } catch (cause) {
    const display = toErrorDisplay(cause)
    appsErrorTitle.value = display.title
    appsErrorMessage.value = display.message
    appsErrorHint.value = display.hint ?? ''
    appsRetryable.value = display.retryable || isAdminApiError(cause)
  } finally {
    appsLoading.value = false
  }
}

async function refreshAll(): Promise<void> {
  await Promise.all([refresh(), loadApps()])
}

function goToApps(): void {
  void router.push({ name: 'apps' })
}

onMounted(() => {
  if (!data.value) void refresh()
  void loadApps()
})
</script>

<template>
  <div class="page">
    <div class="page__head">
      <div>
        <h2 class="page__title">运行概览</h2>
        <p class="page__desc">
          服务实例、Redis 依赖与应用状态的实时视图。
          <span class="page__updated">最近同步 {{ updatedText }}</span>
        </p>
      </div>
      <button
        type="button"
        class="ui-btn ui-btn--outline ui-btn--sm"
        :disabled="refreshing || loading"
        @click="refreshAll"
      >
        <RefreshCw :size="15" :class="{ spin: refreshing || loading }" aria-hidden="true" />
        {{ refreshing || loading ? '刷新中…' : '刷新数据' }}
      </button>
    </div>

    <div v-if="staleData" class="page__banner">
      <ErrorState
        v-if="errorDisplay"
        :title="`刷新失败：${errorDisplay.title}`"
        :message="errorDisplay.message"
        :hint="errorDisplay.hint ?? ''"
        retryable
        :retrying="refreshing"
        @retry="refreshAll"
      />
      <p class="page__banner-note">以下展示的是上一次成功获取的数据，可能已过期。</p>
    </div>

    <div v-if="redisUnavailable" class="page__redis-warning" role="alert">
      <TriangleAlert :size="18" aria-hidden="true" />
      <p>
        Redis 状态为 <strong class="mono">{{ data?.redis }}</strong>：用量计数、配额与 nonce 去重可能不可用，请检查 Redis 连接。
      </p>
    </div>

    <template v-if="loading && !data">
      <div class="stat-grid" aria-busy="true" aria-label="总览数据加载中">
        <div v-for="index in 4" :key="index" class="ui-card stat-card">
          <SkeletonBlock width="44px" height="44px" radius="var(--radius-md)" />
          <div class="stat-card__skeleton">
            <SkeletonBlock width="60%" height="12px" />
            <SkeletonBlock width="40%" height="26px" />
            <SkeletonBlock width="80%" height="12px" />
          </div>
        </div>
      </div>
      <div class="overview-split">
        <div class="ui-card"><div class="ui-card__body"><SkeletonBlock height="180px" /></div></div>
        <div class="ui-card"><div class="ui-card__body"><SkeletonBlock height="220px" /></div></div>
      </div>
    </template>

    <ErrorState
      v-else-if="errorDisplay && !data"
      :title="errorDisplay.title"
      :message="errorDisplay.message"
      :hint="errorDisplay.hint ?? ''"
      retryable
      :retrying="refreshing || loading"
      @retry="refreshAll"
    />

    <template v-else-if="data">
      <div class="stat-grid">
        <div class="ui-card stat-card">
          <span class="stat-card__icon" aria-hidden="true"><AppWindow :size="20" /></span>
          <div>
            <p class="stat-card__label">应用总数</p>
            <p class="stat-card__value">{{ formatNumber(stats.appCount) }}</p>
            <p class="stat-card__sub">
              已启用 {{ formatNumber(stats.enabled) }} · 已停用 {{ formatNumber(stats.disabled) }}
            </p>
          </div>
        </div>

        <div class="ui-card stat-card">
          <span class="stat-card__icon" aria-hidden="true"><Server :size="20" /></span>
          <div>
            <p class="stat-card__label">服务运行时长</p>
            <p class="stat-card__value">{{ stats.uptime }}</p>
            <p class="stat-card__sub">启动于 {{ stats.startedAt }}</p>
          </div>
        </div>

        <div class="ui-card stat-card">
          <span
            class="stat-card__icon"
            :class="{ 'stat-card__icon--danger': !stats.redisUp }"
            aria-hidden="true"
          >
            <Database :size="20" />
          </span>
          <div>
            <p class="stat-card__label">Redis 状态</p>
            <p class="stat-card__value stat-card__value--row">
              <span class="ui-badge" :class="stats.redisUp ? 'ui-badge--up' : 'ui-badge--down'">
                <span class="ui-dot" aria-hidden="true" />
                {{ data.redis === 'UP' ? 'UP · 正常' : `${data.redis} · 异常` }}
              </span>
            </p>
            <p class="stat-card__sub">用量计数与配额依赖 Redis</p>
          </div>
        </div>

        <div class="ui-card stat-card">
          <span class="stat-card__icon" aria-hidden="true"><Gauge :size="20" /></span>
          <div>
            <p class="stat-card__label">服务端版本</p>
            <p class="stat-card__value mono">{{ stats.version }}</p>
            <p class="stat-card__sub">服务端时间 {{ stats.serverTime }}</p>
          </div>
        </div>
      </div>

      <div class="overview-split">
        <section class="ui-card" aria-labelledby="toggle-stats-title">
          <div class="ui-card__header">
            <div>
              <h3 id="toggle-stats-title" class="ui-card__title">应用启停统计</h3>
              <p class="ui-card__desc">当前 MySQL 中应用的启用比例</p>
            </div>
          </div>
          <div class="ui-card__body">
            <div class="toggle-stats">
              <p class="toggle-stats__ratio mono">{{ stats.ratio }}<span>%</span></p>
              <p class="toggle-stats__ratio-desc">
                共 {{ formatNumber(stats.appCount) }} 个应用，{{ formatNumber(stats.enabled) }} 个已启用
              </p>

              <div
                class="toggle-stats__meter"
                role="progressbar"
                :aria-valuenow="stats.ratio"
                aria-valuemin="0"
                aria-valuemax="100"
                :aria-label="`应用启用比例 ${stats.ratio}%`"
              >
                <span class="toggle-stats__meter-fill" :style="{ width: `${stats.ratio}%` }" />
              </div>

              <dl class="toggle-stats__legend">
                <div>
                  <dt><span class="toggle-stats__swatch toggle-stats__swatch--on" aria-hidden="true" />已启用</dt>
                  <dd>{{ formatNumber(stats.enabled) }}</dd>
                </div>
                <div>
                  <dt><span class="toggle-stats__swatch toggle-stats__swatch--off" aria-hidden="true" />已停用</dt>
                  <dd>{{ formatNumber(stats.disabled) }}</dd>
                </div>
              </dl>
            </div>
          </div>
        </section>

        <section class="ui-card" aria-labelledby="recent-apps-title">
          <div class="ui-card__header">
            <div>
              <h3 id="recent-apps-title" class="ui-card__title">最近应用</h3>
              <p class="ui-card__desc">展示前 5 个应用的状态与密钥配置</p>
            </div>
            <button type="button" class="ui-btn ui-btn--ghost ui-btn--sm" @click="goToApps">
              查看全部应用
            </button>
          </div>
          <div class="ui-card__body ui-card__body--flush">
            <div v-if="appsLoading && apps.length === 0" class="apps-skeleton" aria-busy="true" aria-label="应用列表加载中">
              <SkeletonBlock v-for="index in 4" :key="index" height="44px" />
            </div>

            <ErrorState
              v-else-if="appsErrorTitle"
              :title="appsErrorTitle"
              :message="appsErrorMessage"
              :hint="appsErrorHint"
              :retryable="appsRetryable"
              :retrying="appsLoading"
              @retry="loadApps"
            />

            <EmptyState
              v-else-if="recentApps.length === 0"
              title="暂无应用"
              description="请先在服务端 MySQL 中配置应用，然后点击顶部「重载配置」。"
            >
              <button type="button" class="ui-btn ui-btn--outline ui-btn--sm" @click="goToApps">
                前往应用页
              </button>
            </EmptyState>

            <div v-else class="ui-table-wrap">
              <table class="ui-table recent-table">
                <caption class="sr-only">最近应用概览</caption>
                <colgroup>
                  <col class="recent-col--appid" />
                  <col class="recent-col--status" />
                  <col class="recent-col--type" />
                  <col class="recent-col--quota" />
                  <col class="recent-col--secret" />
                  <col class="recent-col--expiry" />
                </colgroup>
                <thead>
                  <tr>
                    <th scope="col">应用 ID</th>
                    <th scope="col">状态</th>
                    <th scope="col">默认类型</th>
                    <th scope="col" class="num">挑战/分钟</th>
                    <th scope="col">Secret</th>
                    <th scope="col">上一密钥到期</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="app in recentApps" :key="app.appId">
                    <td class="mono">{{ app.appId }}</td>
                    <td>
                      <span class="ui-badge" :class="app.enabled ? 'ui-badge--up' : 'ui-badge--down'">
                        <span class="ui-dot" aria-hidden="true" />
                        {{ app.enabled ? '启用' : '停用' }}
                      </span>
                    </td>
                    <td>{{ captchaTypeLabel(app.defaultType) }}</td>
                    <td class="num">{{ formatNumber(app.quotas.challengePerMinute) }}</td>
                    <td>
                      <span class="ui-badge" :class="app.secretConfigured ? 'ui-badge--up' : 'ui-badge--warn'">
                        {{ app.secretConfigured ? '已配置' : '未配置' }}
                      </span>
                    </td>
                    <td class="mono">
                      {{ app.previousSecretActiveUntil ? formatDate(app.previousSecretActiveUntil) : EMPTY_PLACEHOLDER }}
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </section>
      </div>
    </template>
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
  color: var(--color-muted-foreground);
}

.page__banner {
  display: flex;
  flex-direction: column;
  gap: var(--space-xs);
}

.page__banner-note {
  color: var(--status-warn);
  font-size: var(--text-xs);
  padding-left: var(--space-xs);
}

.page__redis-warning {
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
  padding: var(--space-sm) var(--space-md);
  border: 1px solid var(--status-warn-border);
  background: var(--status-warn-bg);
  border-radius: var(--radius-md);
  color: var(--status-warn);
  font-size: var(--text-sm);
}

.page__redis-warning svg {
  flex: none;
  margin-top: 2px;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-md);
}

.stat-card {
  display: flex;
  align-items: flex-start;
  gap: var(--space-md);
  padding: var(--space-lg);
}

.stat-card__icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  flex: none;
  border-radius: var(--radius-md);
  background: var(--status-up-bg);
  border: 1px solid var(--status-up-border);
  color: var(--status-up);
}

.stat-card__icon--danger {
  background: var(--status-down-bg);
  border-color: var(--status-down-border);
  color: var(--status-down);
}

.stat-card__label {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  letter-spacing: 0.02em;
}

.stat-card__value {
  margin-top: 2px;
  font-family: var(--font-display);
  font-size: var(--text-2xl);
  font-weight: 600;
  line-height: 1.25;
}

.stat-card__value--row {
  font-size: var(--text-base);
}

.stat-card__sub {
  margin-top: var(--space-xs);
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  overflow-wrap: anywhere;
}

.stat-card__skeleton {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
}

.overview-split {
  display: grid;
  grid-template-columns: minmax(0, 340px) minmax(0, 1fr);
  gap: var(--space-md);
  align-items: start;
}

.toggle-stats {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
}

.toggle-stats__ratio {
  font-size: var(--text-3xl);
  font-weight: 600;
  line-height: 1.1;
  color: var(--color-foreground);
}

.toggle-stats__ratio span {
  font-size: var(--text-lg);
  color: var(--color-muted-foreground);
  margin-left: 2px;
}

.toggle-stats__ratio-desc {
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
}

.toggle-stats__meter {
  height: 10px;
  margin-top: var(--space-sm);
  border-radius: var(--radius-pill);
  background: var(--color-muted-solid);
  border: 1px solid var(--color-border);
  overflow: hidden;
}

.toggle-stats__meter-fill {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: var(--color-accent);
  transition: width var(--duration-slow) var(--ease-standard);
}

.toggle-stats__legend {
  display: flex;
  gap: var(--space-xl);
  margin: var(--space-sm) 0 0;
}

.toggle-stats__legend div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.toggle-stats__legend dt {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.toggle-stats__legend dd {
  margin: 0;
  font-family: var(--font-mono);
  font-size: var(--text-lg);
  font-weight: 600;
}

.toggle-stats__swatch {
  width: 9px;
  height: 9px;
  border-radius: 3px;
}

.toggle-stats__swatch--on {
  background: var(--color-accent);
}

.toggle-stats__swatch--off {
  background: var(--color-border-strong);
}

.ui-card__body--flush {
  padding: var(--space-md) var(--space-lg) var(--space-lg);
}

.apps-skeleton {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
}

.recent-table {
  table-layout: fixed;
  width: 100%;
  min-width: 0;
}

.recent-col--appid { width: 18%; }
.recent-col--status { width: 12%; }
.recent-col--type { width: 14%; }
.recent-col--quota { width: 12%; }
.recent-col--secret { width: 14%; }
.recent-col--expiry { width: 30%; }

.recent-table th,
.recent-table td {
  overflow-wrap: anywhere;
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
  .recent-table {
    min-width: 560px;
    table-layout: auto;
  }
}

@media (max-width: 1279.98px) {
  .stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .overview-split {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 640px) {
  .stat-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .page__head {
    align-items: flex-start;
  }
}
</style>
