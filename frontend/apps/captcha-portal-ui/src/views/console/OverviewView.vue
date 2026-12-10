<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import {
  Activity,
  AppWindow,
  ArrowRight,
  BarChart3,
  BookOpen,
  CalendarClock,
  CircleCheck,
  Clock3,
  Gauge,
  Plus,
  ShieldCheck,
  Sparkles,
} from 'lucide-vue-next'
import StatePanel from '@/components/ui/StatePanel.vue'
import TypeIcon from '@/components/ui/TypeIcon.vue'
import { toErrorDisplay } from '@/api/errors'
import { fetchApps, fetchAudit } from '@/api/portal'
import type { AuditItem, PortalApp } from '@/api/types'
import { useSession } from '@/stores/session'
import { formatDateTime, formatNumber } from '@/utils/format'

const { user, plan, appCount, setAppCount } = useSession()

const apps = ref<PortalApp[]>([])
const audit = ref<AuditItem[]>([])
const loading = ref(true)
const error = ref('')

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 6) return '夜深了'
  if (hour < 12) return '早上好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

const todayTotals = computed(() => {
  let challenge = 0
  let verify = 0
  for (const app of apps.value) {
    challenge += app.usageToday.challenge
    verify += app.usageToday.verify
  }
  return { challenge, verify }
})

const enabledCount = computed(() => apps.value.filter((app) => app.enabled).length)
const maxApps = computed(() => plan.value?.maxApps ?? 1)
const dailyQuota = computed(() => plan.value?.quotas?.challengePerDay ?? 5000)
const allowedTypeLabels = computed(
  () => plan.value?.allowedTypes?.join(' / ') || 'SLIDER / ROTATE',
)
const quotaPercent = computed(() => {
  if (dailyQuota.value <= 0) return 0
  return Math.min(100, Math.round((todayTotals.value.challenge / dailyQuota.value) * 100))
})

const recentApps = computed(() => apps.value.slice(0, 3))

const quickStart = [
  {
    title: '创建你的第一个应用',
    desc: '生成 appId 与一次性展示的 appSecret。',
    icon: AppWindow,
    to: { name: 'apps' },
  },
  {
    title: '把凭证配置到后端',
    desc: '按接入文档配置签名与 ticket 存储。',
    icon: ShieldCheck,
    to: { name: 'docs' },
  },
  {
    title: '观察用量与异常',
    desc: '查看挑战/校验趋势与最近操作记录。',
    icon: BarChart3,
    to: { name: 'usage' },
  },
]

async function load(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const [appsData, auditData] = await Promise.all([fetchApps(), fetchAudit(6)])
    apps.value = appsData
    audit.value = auditData
    setAppCount(appsData.length)
  } catch (err) {
    error.value = toErrorDisplay(err).message
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="overview">
    <!-- 欢迎卡 -->
    <section class="welcome">
      <div class="welcome__glow" aria-hidden="true" />
      <div class="welcome__content">
        <div>
          <p class="welcome__eyebrow">{{ greeting }}，{{ user?.nickname || '开发者' }}</p>
          <h2 class="welcome__title">欢迎回到 CikVerify 控制台</h2>
          <p class="welcome__desc">
            当前套餐「{{ plan?.name || '体验版' }}」已开通，最多可创建 {{ maxApps }} 个应用。
            创建应用后即可在详情中获取接入代码。
          </p>
        </div>
        <div class="welcome__actions">
          <RouterLink :to="{ name: 'apps', query: { create: '1' } }" class="welcome__cta">
            <Plus :size="17" aria-hidden="true" />
            创建应用
          </RouterLink>
          <RouterLink :to="{ name: 'docs' }" class="welcome__link">
            <BookOpen :size="16" aria-hidden="true" />
            接入文档
          </RouterLink>
        </div>
      </div>
      <ul class="welcome__meta">
        <li>
          <ShieldCheck :size="15" aria-hidden="true" />
          邮箱 {{ user?.email }}
        </li>
        <li>
          <CalendarClock :size="15" aria-hidden="true" />
          注册于 {{ formatDateTime(user?.createdAt) }}
        </li>
        <li>
          <Clock3 :size="15" aria-hidden="true" />
          最近登录 {{ formatDateTime(user?.lastLoginAt) }}
        </li>
      </ul>
    </section>

    <StatePanel
      :loading="loading"
      :error="error"
      :empty="!loading && !error && apps.length === 0"
      empty-title="还没有应用"
      empty-desc="创建第一个应用，获取 appId 与一次性展示的 appSecret，然后按接入文档配置到你的后端。"
      min-height="220px"
    >
      <template #empty-icon>
        <AppWindow :size="24" aria-hidden="true" />
      </template>
      <template #empty-action>
        <RouterLink :to="{ name: 'apps', query: { create: '1' } }" class="ui-btn ui-btn--primary">
          <Plus :size="16" aria-hidden="true" />
          创建第一个应用
        </RouterLink>
      </template>

      <template #default>
        <!-- 统计卡 -->
        <div class="stats">
          <article class="stat-card ui-card">
            <span class="stat-card__icon"><AppWindow :size="18" aria-hidden="true" /></span>
            <div>
              <p class="stat-card__label">应用数量</p>
              <p class="stat-card__value">
                {{ appCount }}<span class="stat-card__unit">/ {{ maxApps }}</span>
              </p>
              <p class="stat-card__hint">已启用 {{ enabledCount }} 个</p>
            </div>
          </article>

          <article class="stat-card ui-card">
            <span class="stat-card__icon"><Activity :size="18" aria-hidden="true" /></span>
            <div>
              <p class="stat-card__label">今日挑战</p>
              <p class="stat-card__value">{{ formatNumber(todayTotals.challenge) }}</p>
              <p class="stat-card__hint">完成校验 {{ formatNumber(todayTotals.verify) }} 次</p>
            </div>
          </article>

          <article class="stat-card ui-card">
            <span class="stat-card__icon"><Gauge :size="18" aria-hidden="true" /></span>
            <div>
              <p class="stat-card__label">每日额度使用</p>
              <p class="stat-card__value">{{ quotaPercent }}<span class="stat-card__unit">%</span></p>
              <div class="stat-card__bar" aria-hidden="true">
                <span :style="{ width: `${quotaPercent}%` }" />
              </div>
            </div>
          </article>

          <article class="stat-card ui-card">
            <span class="stat-card__icon"><Sparkles :size="18" aria-hidden="true" /></span>
            <div>
              <p class="stat-card__label">当前套餐</p>
              <p class="stat-card__value stat-card__value--text">{{ plan?.name || '体验版' }}</p>
              <p class="stat-card__hint">
                {{ allowedTypeLabels }}
              </p>
            </div>
          </article>
        </div>

        <!-- 两栏内容 -->
        <div class="overview__grid">
          <section class="panel ui-card">
            <header class="panel__head">
              <div>
                <h3 class="panel__title">最近应用</h3>
                <p class="panel__desc">按创建时间倒序展示最近 3 个应用</p>
              </div>
              <RouterLink :to="{ name: 'apps' }" class="panel__link">
                全部应用
                <ArrowRight :size="15" aria-hidden="true" />
              </RouterLink>
            </header>

            <ul class="app-list">
              <li v-for="app in recentApps" :key="app.appId" class="app-row">
                <span class="app-row__icon" aria-hidden="true">
                  <TypeIcon :type="app.defaultType" :size="18" />
                </span>
                <div class="app-row__main">
                  <div class="app-row__title-line">
                    <RouterLink :to="{ name: 'apps', query: { app: app.appId } }" class="app-row__name">
                      {{ app.name }}
                    </RouterLink>
                    <span class="ui-badge" :class="app.enabled ? 'ui-badge--success' : 'ui-badge--danger'">
                      <span class="ui-dot" aria-hidden="true" />
                      {{ app.enabled ? '已启用' : '已停用' }}
                    </span>
                  </div>
                  <p class="app-row__meta mono">{{ app.appId }}</p>
                </div>
                <div class="app-row__usage">
                  <p class="app-row__usage-value">{{ formatNumber(app.usageToday.challenge) }}</p>
                  <p class="app-row__usage-label">今日挑战</p>
                </div>
              </li>
            </ul>
          </section>

          <section class="panel ui-card">
            <header class="panel__head">
              <div>
                <h3 class="panel__title">最近操作</h3>
                <p class="panel__desc">账号安全与操作记录</p>
              </div>
              <RouterLink :to="{ name: 'account' }" class="panel__link">
                查看全部
                <ArrowRight :size="15" aria-hidden="true" />
              </RouterLink>
            </header>

            <ul class="audit-list">
              <li v-for="item in audit" :key="`${item.action}-${item.createdAt}`" class="audit-row">
                <CircleCheck :size="15" class="audit-row__icon" aria-hidden="true" />
                <div class="audit-row__main">
                  <p class="audit-row__label">{{ item.actionLabel }}</p>
                  <p class="audit-row__target mono">{{ item.target }}</p>
                </div>
                <time class="audit-row__time">{{ formatDateTime(item.createdAt) }}</time>
              </li>
              <li v-if="audit.length === 0" class="audit-empty">暂无操作记录</li>
            </ul>
          </section>
        </div>

        <!-- 快速开始 -->
        <section class="panel ui-card quickstart">
          <header class="panel__head">
            <div>
              <h3 class="panel__title">快速开始</h3>
              <p class="panel__desc">按顺序完成以下三步即可上线</p>
            </div>
          </header>
          <ol class="quickstart__list">
            <li v-for="(item, index) in quickStart" :key="item.title" class="quickstart__item">
              <span class="quickstart__index mono">0{{ index + 1 }}</span>
              <span class="quickstart__icon" aria-hidden="true">
                <component :is="item.icon" :size="18" />
              </span>
              <div class="quickstart__body">
                <p class="quickstart__title">{{ item.title }}</p>
                <p class="quickstart__desc">{{ item.desc }}</p>
              </div>
              <RouterLink :to="item.to" class="ui-btn ui-btn--ghost ui-btn--sm quickstart__go">
                前往
                <ArrowRight :size="14" aria-hidden="true" />
              </RouterLink>
            </li>
          </ol>
        </section>
      </template>
    </StatePanel>
  </div>
</template>

<style scoped>
.overview {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
}

/* 欢迎卡 */
.welcome {
  position: relative;
  overflow: hidden;
  padding: var(--space-xl);
  border-radius: var(--radius-xl);
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  box-shadow: var(--shadow-sm);
}

.welcome__glow {
  position: absolute;
  inset: 0;
  background:
    radial-gradient(28rem 16rem at 100% 0%, rgba(91, 108, 255, 0.14), transparent 62%),
    radial-gradient(22rem 14rem at 0% 100%, rgba(124, 92, 255, 0.1), transparent 60%);
  pointer-events: none;
}

.welcome__content {
  position: relative;
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-lg);
}

.welcome__eyebrow {
  color: var(--brand-700);
  font-size: var(--text-sm);
  font-weight: 600;
}

.welcome__title {
  margin-top: 6px;
  font-size: var(--text-2xl);
}

.welcome__desc {
  margin-top: var(--space-sm);
  max-width: 62ch;
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.8;
}

.welcome__actions {
  display: flex;
  align-items: center;
  gap: var(--space-md);
  flex-wrap: wrap;
}

.welcome__cta {
  display: inline-flex;
  align-items: center;
  gap: var(--space-sm);
  min-height: 42px;
  padding: 9px 18px;
  border-radius: var(--radius-sm);
  background: var(--brand-gradient);
  color: #fff;
  font-size: var(--text-sm);
  font-weight: 600;
  box-shadow: var(--shadow-brand);
  transition: filter var(--duration-fast) var(--ease-standard);
}

.welcome__cta:hover {
  color: #fff;
  filter: brightness(1.04);
  text-decoration: none;
}

.welcome__link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
}

.welcome__meta {
  position: relative;
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-md) var(--space-lg);
  margin-top: var(--space-lg);
  padding-top: var(--space-md);
  border-top: 1px solid var(--color-border);
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.welcome__meta li {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.welcome__meta svg {
  color: var(--brand-500);
}

/* 统计卡 */
.stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-md);
  margin-top: var(--space-lg);
}

.stat-card {
  display: flex;
  align-items: flex-start;
  gap: var(--space-md);
  padding: var(--space-lg);
}

.stat-card__icon {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  flex: none;
  border-radius: var(--radius-md);
  background: var(--brand-gradient-soft);
  color: var(--brand-600);
}

.stat-card__label {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.stat-card__value {
  margin-top: 2px;
  font-family: var(--font-display);
  font-size: var(--text-2xl);
  font-weight: 700;
  line-height: 1.2;
  letter-spacing: -0.02em;
}

.stat-card__value--text {
  font-size: var(--text-lg);
  padding-block: 4px;
}

.stat-card__unit {
  margin-left: 4px;
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  font-weight: 500;
}

.stat-card__hint {
  margin-top: 4px;
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.stat-card__bar {
  height: 5px;
  margin-top: 8px;
  border-radius: var(--radius-pill);
  background: var(--color-bg-soft);
  overflow: hidden;
}

.stat-card__bar span {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: var(--brand-gradient);
  transition: width var(--duration-slow) var(--ease-standard);
}

/* 两栏 */
.overview__grid {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(0, 0.85fr);
  gap: var(--space-md);
  margin-top: var(--space-lg);
}

.panel {
  padding: var(--space-lg);
}

.panel__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
  margin-bottom: var(--space-md);
}

.panel__title {
  font-size: var(--text-md);
}

.panel__desc {
  margin-top: 2px;
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.panel__link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: var(--text-xs);
  white-space: nowrap;
}

.app-list,
.audit-list {
  display: flex;
  flex-direction: column;
}

.app-row {
  display: flex;
  align-items: center;
  gap: var(--space-md);
  padding-block: var(--space-sm);
  border-bottom: 1px solid var(--color-border);
}

.app-row:last-child {
  border-bottom: none;
}

.app-row__icon {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  flex: none;
  border-radius: var(--radius-sm);
  background: var(--color-surface-sunken);
  color: var(--brand-600);
}

.app-row__main {
  flex: 1;
  min-width: 0;
}

.app-row__title-line {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  flex-wrap: wrap;
}

.app-row__name {
  color: var(--color-text);
  font-weight: 600;
  font-size: var(--text-sm);
}

.app-row__name:hover {
  color: var(--brand-700);
}

.app-row__meta {
  margin-top: 2px;
  color: var(--color-text-subtle);
  font-size: var(--text-xs);
}

.app-row__usage {
  text-align: right;
  flex: none;
}

.app-row__usage-value {
  font-family: var(--font-mono);
  font-size: var(--text-sm);
  font-weight: 600;
}

.app-row__usage-label {
  color: var(--color-text-subtle);
  font-size: 0.6875rem;
}

.audit-row {
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
  padding-block: var(--space-sm);
  border-bottom: 1px solid var(--color-border);
}

.audit-row:last-child {
  border-bottom: none;
}

.audit-row__icon {
  color: var(--color-success);
  flex: none;
  margin-top: 3px;
}

.audit-row__main {
  flex: 1;
  min-width: 0;
}

.audit-row__label {
  font-size: var(--text-sm);
}

.audit-row__target {
  color: var(--color-text-subtle);
  font-size: var(--text-xs);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.audit-row__time {
  flex: none;
  color: var(--color-text-subtle);
  font-size: 0.6875rem;
  font-family: var(--font-mono);
}

.audit-empty {
  padding-block: var(--space-lg);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  text-align: center;
}

/* 快速开始 */
.quickstart {
  margin-top: var(--space-lg);
}

.quickstart__list {
  display: flex;
  flex-direction: column;
}

.quickstart__item {
  display: flex;
  align-items: center;
  gap: var(--space-md);
  padding-block: var(--space-md);
  border-bottom: 1px solid var(--color-border);
}

.quickstart__item:last-child {
  border-bottom: none;
  padding-bottom: 0;
}

.quickstart__index {
  color: var(--brand-500);
  font-size: var(--text-sm);
  font-weight: 600;
  flex: none;
  width: 26px;
}

.quickstart__icon {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  flex: none;
  border-radius: var(--radius-sm);
  background: var(--brand-gradient-soft);
  color: var(--brand-600);
}

.quickstart__body {
  flex: 1;
  min-width: 0;
}

.quickstart__title {
  font-weight: 600;
  font-size: var(--text-sm);
}

.quickstart__desc {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
  margin-top: 2px;
}

.quickstart__go {
  flex: none;
}

@media (max-width: 1100px) {
  .stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .overview__grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .welcome {
    padding: var(--space-lg);
  }

  .stats {
    grid-template-columns: 1fr;
  }

  .quickstart__item {
    align-items: flex-start;
    flex-wrap: wrap;
  }

  .quickstart__go {
    margin-left: 62px;
  }

  .app-row__usage {
    display: none;
  }
}
</style>
