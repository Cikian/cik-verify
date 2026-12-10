<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import {
  ArrowRight,
  Building2,
  Check,
  Clock3,
  Gauge,
  Mail,
  ShieldCheck,
  Sparkles,
  Zap,
} from 'lucide-vue-next'
import { useMeta } from '@/stores/meta'
import { useSession } from '@/stores/session'
import { formatNumber } from '@/utils/format'
import { captchaTypeLabel } from '@/api/types'

const { meta } = useMeta()
const { user, plan, appCount } = useSession()

const supportEmail = computed(() => meta.value.service.supportEmail || 'support@cikian.cn')

const currentPlan = computed(() => plan.value)
const maxApps = computed(() => currentPlan.value?.maxApps ?? 1)
const usagePercent = computed(() => {
  if (maxApps.value <= 0) return 0
  return Math.min(100, Math.round((appCount.value / maxApps.value) * 100))
})

const quotas = computed(() => {
  const value = currentPlan.value?.quotas
  return [
    { label: '挑战 / 分钟', value: value ? formatNumber(value.challengePerMinute) : '30' },
    { label: '校验 / 分钟', value: value ? formatNumber(value.verifyPerMinute) : '60' },
    { label: '挑战 / 每日', value: value ? formatNumber(value.challengePerDay) : '5,000' },
    { label: 'Ticket TTL', value: `${currentPlan.value?.ticketTtlSeconds ?? 120} 秒` },
  ]
})

const comparison = [
  { feature: '应用数量', trial: '1 个', pro: '更多（规划中）', enterprise: '定制' },
  { feature: '验证码类型', trial: 'SLIDER / ROTATE', pro: '全部 5 种', enterprise: '全部 5 种' },
  { feature: '挑战 / 分钟', trial: '30', pro: '更高', enterprise: '定制' },
  { feature: '每日挑战', trial: '5,000', pro: '更高', enterprise: '定制' },
  { feature: '自定义主题', trial: '—', pro: '支持', enterprise: '支持' },
  { feature: '用量告警', trial: '—', pro: '支持', enterprise: '支持' },
  { feature: '支持方式', trial: '社区 / 邮件', pro: '邮件优先', enterprise: '专属支持' },
]

const proFeatures = [
  '更多应用数量与更高挑战 / 校验配额',
  '开放 CONCAT / WORD_IMAGE_CLICK / POW',
  '自定义验证码主题与品牌样式',
  '用量告警与邮件优先支持',
]

const enterpriseFeatures = [
  '按业务量定制的配额与计费',
  '独立部署 / 私有化方案沟通',
  '专属技术支持与接入协助',
  'SLA 与安全合规材料',
]
</script>

<template>
  <div class="plan">
    <header class="plan__head">
      <h2 class="plan__title">套餐与升级</h2>
      <p class="plan__desc">
        当前账号使用体验版。专业版与企业版正在准备中，正式开放前可通过邮件沟通容量与接入需求。
      </p>
    </header>

    <!-- 当前套餐 -->
    <section class="plan-current">
      <div class="plan-current__glow" aria-hidden="true" />
      <div class="plan-current__main">
        <div>
          <span class="plan-current__badge">
            <ShieldCheck :size="14" aria-hidden="true" />
            当前套餐
          </span>
          <h3 class="plan-current__name">{{ currentPlan?.name || '体验版' }}</h3>
          <p class="plan-current__desc">
            {{ currentPlan?.description || '免费体验，适合个人项目验证' }}
          </p>
          <p class="plan-current__account">
            账号 {{ user?.email }} · 已使用 {{ appCount }} / {{ maxApps }} 个应用
          </p>
        </div>

        <div class="plan-current__usage">
          <p class="plan-current__usage-label">应用额度使用</p>
          <div class="plan-current__bar" aria-hidden="true">
            <span :style="{ width: `${usagePercent}%` }" />
          </div>
          <p class="plan-current__usage-value mono">{{ appCount }} / {{ maxApps }}</p>
          <RouterLink :to="{ name: 'apps' }" class="plan-current__link">
            管理应用
            <ArrowRight :size="14" aria-hidden="true" />
          </RouterLink>
        </div>
      </div>

      <dl class="plan-current__quotas">
        <div v-for="item in quotas" :key="item.label">
          <dt>{{ item.label }}</dt>
          <dd class="mono">{{ item.value }}</dd>
        </div>
      </dl>

      <div class="plan-current__types">
        <span class="plan-current__types-label">允许类型</span>
        <span v-for="type in currentPlan?.allowedTypes || ['SLIDER', 'ROTATE']" :key="type" class="ui-badge ui-badge--brand">
          {{ captchaTypeLabel(type) }}
        </span>
        <span class="plan-current__types-hint">
          体验版仅开放 SLIDER / ROTATE；其余类型将在专业版开放。
        </span>
      </div>
    </section>

    <!-- 升级占位 -->
    <div class="plan__upgrade-grid">
      <article class="upgrade-card ui-card">
        <header class="upgrade-card__head">
          <div class="upgrade-card__title-line">
            <span class="upgrade-card__icon" aria-hidden="true"><Sparkles :size="20" /></span>
            <div>
              <h3 class="upgrade-card__name">专业版</h3>
              <p class="upgrade-card__desc">面向正式业务，更高配额与全部类型</p>
            </div>
          </div>
          <span class="ui-badge ui-badge--warning">
            <Clock3 :size="12" aria-hidden="true" />
            即将上线
          </span>
        </header>

        <ul class="upgrade-card__features">
          <li v-for="feature in proFeatures" :key="feature">
            <Check :size="16" aria-hidden="true" />
            <span>{{ feature }}</span>
          </li>
        </ul>

        <a
          :href="`mailto:${supportEmail}?subject=${encodeURIComponent('咨询 CikVerify 专业版')}`"
          class="ui-btn ui-btn--secondary ui-btn--block"
        >
          <Mail :size="16" aria-hidden="true" />
          联系升级
        </a>
      </article>

      <article class="upgrade-card ui-card upgrade-card--muted">
        <header class="upgrade-card__head">
          <div class="upgrade-card__title-line">
            <span class="upgrade-card__icon" aria-hidden="true"><Building2 :size="20" /></span>
            <div>
              <h3 class="upgrade-card__name">企业版</h3>
              <p class="upgrade-card__desc">定制配额、私有化与专属支持</p>
            </div>
          </div>
          <span class="ui-badge">
            <Clock3 :size="12" aria-hidden="true" />
            规划中
          </span>
        </header>

        <ul class="upgrade-card__features">
          <li v-for="feature in enterpriseFeatures" :key="feature">
            <Check :size="16" aria-hidden="true" />
            <span>{{ feature }}</span>
          </li>
        </ul>

        <a
          :href="`mailto:${supportEmail}?subject=${encodeURIComponent('咨询 CikVerify 企业版')}`"
          class="ui-btn ui-btn--secondary ui-btn--block"
        >
          <Mail :size="16" aria-hidden="true" />
          联系我们
        </a>
      </article>
    </div>

    <!-- 对比 -->
    <section class="plan-table ui-card">
      <header class="plan-table__head">
        <div>
          <h3 class="plan-table__title">套餐对比</h3>
          <p class="plan-table__desc">正式定价与配额以专业版发布时为准</p>
        </div>
        <span class="ui-badge">
          <Gauge :size="12" aria-hidden="true" />
          当前为体验版
        </span>
      </header>

      <div class="ui-table-wrap">
        <table class="ui-table">
          <thead>
            <tr>
              <th scope="col">能力</th>
              <th scope="col">体验版</th>
              <th scope="col">专业版</th>
              <th scope="col">企业版</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in comparison" :key="row.feature">
              <td>{{ row.feature }}</td>
              <td>{{ row.trial }}</td>
              <td>{{ row.pro }}</td>
              <td>{{ row.enterprise }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <section class="plan-note ui-card">
      <span class="plan-note__icon" aria-hidden="true"><Zap :size="18" /></span>
      <div>
        <p class="plan-note__title">升级前可以先做这些</p>
        <ul class="plan-note__list">
          <li>删除不再使用的体验版应用来释放应用额度；</li>
          <li>在「用量统计」确认当前调用量，评估需要的配额；</li>
          <li>通过页脚或下方邮箱联系平台，提前沟通专业版上线通知。</li>
        </ul>
      </div>
    </section>
  </div>
</template>

<style scoped>
.plan {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
}

.plan__head {
  max-width: 72ch;
}

.plan__title {
  font-size: var(--text-2xl);
}

.plan__desc {
  margin-top: var(--space-xs);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.7;
}

/* 当前套餐 */
.plan-current {
  position: relative;
  overflow: hidden;
  padding: var(--space-xl);
  border-radius: var(--radius-xl);
  background: #14162b;
  color: #fff;
  box-shadow: var(--shadow-lg);
}

.plan-current__glow {
  position: absolute;
  inset: 0;
  background:
    radial-gradient(30rem 20rem at 0% 0%, rgba(91, 108, 255, 0.5), transparent 62%),
    radial-gradient(26rem 18rem at 100% 100%, rgba(124, 92, 255, 0.36), transparent 60%);
  pointer-events: none;
}

.plan-current__main {
  position: relative;
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-xl);
}

.plan-current__badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border-radius: var(--radius-pill);
  border: 1px solid rgba(255, 255, 255, 0.18);
  background: rgba(255, 255, 255, 0.08);
  color: #c3cbff;
  font-size: var(--text-xs);
  font-weight: 600;
}

.plan-current__name {
  margin-top: var(--space-md);
  color: #fff;
  font-size: var(--text-2xl);
}

.plan-current__desc {
  margin-top: var(--space-xs);
  color: rgba(232, 235, 255, 0.7);
  font-size: var(--text-sm);
}

.plan-current__account {
  margin-top: var(--space-sm);
  color: rgba(232, 235, 255, 0.5);
  font-size: var(--text-xs);
}

.plan-current__usage {
  width: 220px;
  max-width: 100%;
  padding: var(--space-md);
  border-radius: var(--radius-md);
  border: 1px solid rgba(255, 255, 255, 0.14);
  background: rgba(255, 255, 255, 0.06);
}

.plan-current__usage-label {
  color: rgba(232, 235, 255, 0.7);
  font-size: var(--text-xs);
}

.plan-current__bar {
  height: 6px;
  margin-top: var(--space-sm);
  border-radius: var(--radius-pill);
  background: rgba(255, 255, 255, 0.14);
  overflow: hidden;
}

.plan-current__bar span {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, #8f9cff, #b9a7ff);
  transition: width var(--duration-slow) var(--ease-standard);
}

.plan-current__usage-value {
  margin-top: var(--space-sm);
  color: #fff;
  font-size: var(--text-sm);
}

.plan-current__link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-top: var(--space-sm);
  color: #c3cbff;
  font-size: var(--text-xs);
}

.plan-current__link:hover {
  color: #fff;
}

.plan-current__quotas {
  position: relative;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-md);
  margin: var(--space-xl) 0 0;
  padding-top: var(--space-lg);
  border-top: 1px solid rgba(255, 255, 255, 0.12);
}

.plan-current__quotas dt {
  color: rgba(232, 235, 255, 0.55);
  font-size: var(--text-xs);
}

.plan-current__quotas dd {
  margin: 3px 0 0;
  color: #fff;
  font-size: var(--text-lg);
  font-weight: 600;
}

.plan-current__types {
  position: relative;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-sm);
  margin-top: var(--space-lg);
}

.plan-current__types-label {
  color: rgba(232, 235, 255, 0.55);
  font-size: var(--text-xs);
}

.plan-current__types :deep(.ui-badge--brand) {
  background: rgba(255, 255, 255, 0.12);
  border-color: rgba(255, 255, 255, 0.2);
  color: #dfe3ff;
}

.plan-current__types-hint {
  color: rgba(232, 235, 255, 0.45);
  font-size: var(--text-xs);
}

/* 升级卡 */
.plan__upgrade-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-md);
}

.upgrade-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
  padding: var(--space-lg);
}

.upgrade-card--muted {
  background: var(--color-surface-muted);
}

.upgrade-card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
}

.upgrade-card__title-line {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
}

.upgrade-card__icon {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  flex: none;
  border-radius: var(--radius-md);
  background: var(--brand-gradient-soft);
  color: var(--brand-600);
}

.upgrade-card__name {
  font-size: var(--text-md);
}

.upgrade-card__desc {
  margin-top: 2px;
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.upgrade-card__features {
  display: flex;
  flex-direction: column;
  gap: 8px;
  flex: 1;
  font-size: var(--text-sm);
  color: var(--color-text-secondary);
}

.upgrade-card__features li {
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
}

.upgrade-card__features svg {
  flex: none;
  margin-top: 3px;
  color: var(--brand-500);
}

/* 对比 */
.plan-table {
  padding: var(--space-lg);
}

.plan-table__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
  margin-bottom: var(--space-md);
}

.plan-table__title {
  font-size: var(--text-md);
}

.plan-table__desc {
  margin-top: 2px;
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

/* 提示 */
.plan-note {
  display: flex;
  align-items: flex-start;
  gap: var(--space-md);
  padding: var(--space-lg);
}

.plan-note__icon {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  flex: none;
  border-radius: var(--radius-sm);
  background: var(--brand-gradient-soft);
  color: var(--brand-600);
}

.plan-note__title {
  font-weight: 600;
  font-size: var(--text-sm);
}

.plan-note__list {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-top: var(--space-sm);
  padding-left: 1.2em;
  list-style: disc;
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.7;
}

@media (max-width: 1023.98px) {
  .plan-current__quotas {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 860px) {
  .plan__upgrade-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .plan-current {
    padding: var(--space-lg);
  }

  .plan-current__usage {
    width: 100%;
  }

  .plan-current__quotas {
    grid-template-columns: 1fr 1fr;
  }

  .plan-note {
    flex-direction: column;
  }
}
</style>
