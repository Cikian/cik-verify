<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import { ArrowRight, Check, Clock3, Mail, Sparkles } from 'lucide-vue-next'
import type { Plan } from '@/api/types'
import { formatNumber } from '@/utils/format'
import { useSession } from '@/stores/session'

const props = withDefaults(defineProps<{ plans: readonly Plan[]; supportEmail?: string }>(), {
  supportEmail: 'noreply@cikian.cn',
})

const { isAuthenticated } = useSession()

const trialPlan = computed(
  () => props.plans.find((plan) => plan.code === 'TRIAL') ?? props.plans[0] ?? null,
)

const trialFeatures = computed(() => {
  if (!trialPlan.value) return []
  const quotas = trialPlan.value.quotas
  return [
    `最多 ${trialPlan.value.maxApps} 个应用`,
    `${trialPlan.value.allowedTypes.join(' / ')} 两种验证码类型`,
    `挑战 ${quotas.challengePerMinute}/分钟、校验 ${quotas.verifyPerMinute}/分钟`,
    `每日挑战 ${formatNumber(quotas.challengePerDay)} 次`,
    '用量图表与安全操作记录',
    '自助创建、轮换、启停与删除应用',
  ]
})

const proFeatures = [
  '更多应用数量与更高配额',
  '开放 CONCAT / WORD_IMAGE_CLICK / POW 全部类型',
  '自定义验证码主题与品牌样式',
  '用量告警与优先级支持',
]
</script>

<template>
  <section id="pricing" class="section pricing">
    <div class="container">
      <div class="pricing__head">
        <span class="section__eyebrow">定价</span>
        <h2 class="section__title">从免费体验版开始，按业务规模升级</h2>
        <p class="section__desc">
          注册即可获得体验版额度，无需信用卡。专业版与企业版正在准备中，届时可在线升级或联系我们。
        </p>
      </div>

      <div class="pricing__grid">
        <article class="pricing__card ui-card ui-card--raised">
          <header class="pricing__card-head">
            <div>
              <p class="pricing__plan-name">{{ trialPlan?.name || '体验版' }}</p>
              <p class="pricing__plan-desc">{{ trialPlan?.description || '免费体验，适合个人项目验证' }}</p>
            </div>
            <span class="ui-badge ui-badge--success">当前可用</span>
          </header>

          <p class="pricing__price">
            <span class="pricing__amount">¥0</span>
            <span class="pricing__period">/ 永久免费</span>
          </p>

          <ul class="pricing__features">
            <li v-for="feature in trialFeatures" :key="feature">
              <Check :size="16" aria-hidden="true" />
              <span>{{ feature }}</span>
            </li>
          </ul>

          <RouterLink
            v-if="!isAuthenticated"
            :to="{ name: 'register' }"
            class="ui-btn ui-btn--primary ui-btn--lg pricing__cta"
          >
            免费注册
            <ArrowRight :size="17" aria-hidden="true" />
          </RouterLink>
          <RouterLink v-else :to="{ name: 'overview' }" class="ui-btn ui-btn--primary ui-btn--lg pricing__cta">
            进入控制台
            <ArrowRight :size="17" aria-hidden="true" />
          </RouterLink>
        </article>

        <article class="pricing__card ui-card pricing__card--muted">
          <header class="pricing__card-head">
            <div>
              <p class="pricing__plan-name">专业版</p>
              <p class="pricing__plan-desc">面向正式业务，更高配额与全部验证码类型</p>
            </div>
            <span class="ui-badge ui-badge--warning">
              <Clock3 :size="12" aria-hidden="true" />
              即将上线
            </span>
          </header>

          <p class="pricing__price">
            <span class="pricing__amount pricing__amount--muted">敬请期待</span>
          </p>

          <ul class="pricing__features pricing__features--muted">
            <li v-for="feature in proFeatures" :key="feature">
              <Sparkles :size="16" aria-hidden="true" />
              <span>{{ feature }}</span>
            </li>
          </ul>

          <a :href="`mailto:${supportEmail}?subject=${encodeURIComponent('咨询 CikVerify 专业版')}`" class="ui-btn ui-btn--secondary ui-btn--lg pricing__cta">
            <Mail :size="17" aria-hidden="true" />
            联系升级
          </a>
        </article>
      </div>

      <p class="pricing__note">
        * 专业版 / 企业版功能与价格以正式发布为准；当前仅提供体验版自助注册。如需提前沟通容量规划，请联系
        <a :href="`mailto:${supportEmail}`">{{ supportEmail }}</a>。
      </p>
    </div>
  </section>
</template>

<style scoped>
.pricing {
  background: linear-gradient(180deg, rgba(255, 255, 255, 0) 0%, rgba(91, 108, 255, 0.04) 42%, rgba(255, 255, 255, 0) 100%);
}

.pricing__head {
  max-width: 640px;
}

.pricing__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-lg);
  margin-top: var(--space-2xl);
  align-items: stretch;
}

.pricing__card {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
  padding: var(--space-xl);
}

.pricing__card--muted {
  background: var(--color-surface-muted);
  box-shadow: none;
}

.pricing__card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
}

.pricing__plan-name {
  font-size: var(--text-lg);
  font-weight: 600;
}

.pricing__plan-desc {
  margin-top: 4px;
  color: var(--color-text-muted);
  font-size: var(--text-sm);
}

.pricing__price {
  display: flex;
  align-items: baseline;
  gap: var(--space-sm);
  padding-bottom: var(--space-lg);
  border-bottom: 1px solid var(--color-border);
}

.pricing__amount {
  font-family: var(--font-display);
  font-size: 2.5rem;
  font-weight: 700;
  letter-spacing: -0.03em;
  line-height: 1;
}

.pricing__amount--muted {
  font-size: 1.75rem;
  color: var(--color-text-muted);
}

.pricing__period {
  color: var(--color-text-muted);
  font-size: var(--text-sm);
}

.pricing__features {
  display: flex;
  flex-direction: column;
  gap: 10px;
  flex: 1;
  font-size: var(--text-sm);
  color: var(--color-text-secondary);
}

.pricing__features li {
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
}

.pricing__features svg {
  flex: none;
  margin-top: 3px;
  color: var(--color-success);
}

.pricing__features--muted svg {
  color: var(--brand-500);
}

.pricing__cta {
  width: 100%;
}

.pricing__note {
  margin-top: var(--space-lg);
  color: var(--color-text-subtle);
  font-size: var(--text-xs);
  line-height: 1.7;
}

@media (max-width: 860px) {
  .pricing__grid {
    grid-template-columns: 1fr;
  }
}
</style>
