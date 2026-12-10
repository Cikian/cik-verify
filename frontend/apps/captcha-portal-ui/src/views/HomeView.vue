<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { RouterLink } from 'vue-router'
import {
  ArrowRight,
  BadgeCheck,
  Check,
  CircleDollarSign,
  Code2,
  Database,
  Gauge,
  KeyRound,
  MousePointerClick,
  ShieldCheck,
  Sparkles,
  Zap,
} from 'lucide-vue-next'
import CaptchaDemo from '@/components/marketing/CaptchaDemo.vue'
import FaqSection from '@/components/marketing/FaqSection.vue'
import PricingSection from '@/components/marketing/PricingSection.vue'
import TypeIcon from '@/components/ui/TypeIcon.vue'
import { useMeta } from '@/stores/meta'
import { useSession } from '@/stores/session'
import type { Plan } from '@/api/types'

const { meta, loadMeta } = useMeta()
const { isAuthenticated } = useSession()

const captchaTypes = computed(() => meta.value.captchaTypes)
const plans = computed<Plan[]>(() =>
  meta.value.plans.map((plan) => ({
    ...plan,
    allowedTypes: [...plan.allowedTypes],
    quotas: { ...plan.quotas },
  })),
)
const supportEmail = computed(() => meta.value.service.supportEmail)

const stats = [
  { value: '5 种', label: '验证码类型', icon: ShieldCheck },
  { value: '< 120s', label: 'ticket 默认有效期', icon: KeyRound },
  { value: '3 步', label: '完成接入', icon: Zap },
  { value: '0', label: '第三方统计脚本', icon: BadgeCheck },
]

const steps = [
  {
    title: '注册并创建应用',
    desc: '邮箱验证后登录控制台，为你的业务创建应用。系统生成 appId，并一次性展示 appSecret。',
    icon: KeyRound,
    code: 'POST /portal/v1/apps\n{ "name": "我的商城" }',
  },
  {
    title: '后端配置签名',
    desc: '把 appId / appSecret 配置到你的后端，由接入包完成 HMAC 签名与 ticket 存储，浏览器全程接触不到 secret。',
    icon: Code2,
    code: 'ck:\n  captcha:\n    app-id: ck3f9x2ab7\n    app-secret: ${CAPTCHA_APP_SECRET}',
  },
  {
    title: '前端打开验证码',
    desc: '安装 @cikian/captcha-web，浏览器只调用你的同源 /api/captcha/** 接口；验证成功拿到一次性 ticket。',
    icon: MousePointerClick,
    code: "const ticket = await captcha.open()\nawait fetch('/api/orders', { ... })",
  },
]

function typeLimitLabel(type: string): string {
  return ['SLIDER', 'ROTATE'].includes(type) ? '体验版可用' : '专业版规划'
}

onMounted(() => {
  void loadMeta()
})
</script>

<template>
  <div class="home">
    <!-- ============================= Hero ============================= -->
    <section class="hero">
      <div class="container hero__inner">
        <div class="hero__copy">
          <span class="section__eyebrow hero__eyebrow">
            <Sparkles :size="14" aria-hidden="true" />
            客户自助门户已上线 · 体验版免费
          </span>

          <h1 class="hero__title">
            让每一次人机验证<br />
            <span class="gradient-text">快速、安静、可信</span>
          </h1>

          <p class="hero__desc">
            CikVerify 提供 5 种行为验证码能力，覆盖注册登录、防刷、领券与关键操作。
            邮箱注册即可自助创建应用，拿到 appId / appSecret，5 分钟接入你的业务。
          </p>

          <div class="hero__actions">
            <RouterLink
              v-if="!isAuthenticated"
              :to="{ name: 'register' }"
              class="ui-btn ui-btn--primary ui-btn--lg hero__cta"
            >
              免费注册
              <ArrowRight :size="18" aria-hidden="true" />
            </RouterLink>
            <RouterLink v-else :to="{ name: 'overview' }" class="ui-btn ui-btn--primary ui-btn--lg hero__cta">
              进入控制台
              <ArrowRight :size="18" aria-hidden="true" />
            </RouterLink>
            <a href="#features" class="ui-btn ui-btn--outline ui-btn--lg">了解能力</a>
          </div>

          <ul class="hero__points">
            <li><Check :size="15" aria-hidden="true" />体验版免费，无需信用卡</li>
            <li><Check :size="15" aria-hidden="true" />官方 CDN 加载 tac 资源</li>
            <li><Check :size="15" aria-hidden="true" />secret 只在创建/轮换时展示一次</li>
          </ul>
        </div>

        <div class="hero__demo">
          <CaptchaDemo />
        </div>
      </div>

      <div class="container">
        <ul class="hero__stats">
          <li v-for="item in stats" :key="item.label" class="hero__stat">
            <span class="hero__stat-icon" aria-hidden="true">
              <component :is="item.icon" :size="17" />
            </span>
            <div>
              <p class="hero__stat-value">{{ item.value }}</p>
              <p class="hero__stat-label">{{ item.label }}</p>
            </div>
          </li>
        </ul>
      </div>
    </section>

    <!-- ============================ 能力区 ============================ -->
    <section id="features" class="section features">
      <div class="container">
        <div class="features__head">
          <span class="section__eyebrow">产品能力</span>
          <h2 class="section__title">一套 SDK，覆盖 5 种验证码形态</h2>
          <p class="section__desc">
            按业务场景选择验证强度：图片交互更直观，工作量证明更轻量；
            全部类型共享同一套签名、配额与一次性 ticket 体系。
          </p>
        </div>

        <div class="features__grid">
          <article
            v-for="type in captchaTypes"
            :key="type.type"
            class="feature-card ui-card ui-card--interactive"
          >
            <div class="feature-card__icon" aria-hidden="true">
              <TypeIcon :type="type.type" :size="22" />
            </div>
            <div class="feature-card__head">
              <h3 class="feature-card__title">{{ type.name }}</h3>
              <span
                class="ui-badge"
                :class="typeLimitLabel(type.type) === '体验版可用' ? 'ui-badge--brand' : ''"
              >
                {{ typeLimitLabel(type.type) }}
              </span>
            </div>
            <p class="feature-card__desc">{{ type.description }}</p>
            <p class="feature-card__type mono">{{ type.type }}</p>
          </article>
        </div>

        <div class="features__note">
          <Gauge :size="16" aria-hidden="true" />
          <span>
            体验版配额：挑战 30 次/分钟、校验 60 次/分钟、每日 5000 次挑战；超过时返回 4290 / 4291，
            客户端可按 <code class="mono">Retry-After</code> 退避。
          </span>
        </div>
      </div>
    </section>

    <!-- ============================ 接入步骤 ============================ -->
    <section id="steps" class="section steps">
      <div class="container">
        <div class="steps__head">
          <span class="section__eyebrow">接入步骤</span>
          <h2 class="section__title">三步接入，浏览器不接触密钥</h2>
          <p class="section__desc">
            从前端到后端都使用官方 npm / Maven 依赖，不需要复制 tac 静态资源，也不需要自己拼签名。
          </p>
        </div>

        <ol class="steps__list">
          <li v-for="(step, index) in steps" :key="step.title" class="step-card ui-card">
            <div class="step-card__top">
              <span class="step-card__index mono">0{{ index + 1 }}</span>
              <span class="step-card__icon" aria-hidden="true">
                <component :is="step.icon" :size="19" />
              </span>
            </div>
            <h3 class="step-card__title">{{ step.title }}</h3>
            <p class="step-card__desc">{{ step.desc }}</p>
            <pre class="step-card__code"><code>{{ step.code }}</code></pre>
          </li>
        </ol>

        <div class="steps__foot">
          <RouterLink :to="{ name: 'docs' }" class="ui-btn ui-btn--secondary">
            查看完整接入文档
            <ArrowRight :size="16" aria-hidden="true" />
          </RouterLink>
          <span class="steps__foot-hint">
            文档需要登录后查看；注册完成后会自动进入控制台。
          </span>
        </div>
      </div>
    </section>

    <!-- ============================== 价格 ============================== -->
    <PricingSection :plans="plans" :support-email="supportEmail" />

    <!-- ============================== FAQ ============================== -->
    <FaqSection />

    <!-- ============================== 底部 CTA ============================== -->
    <section class="section cta">
      <div class="container">
        <div class="cta__panel">
          <div class="cta__glow" aria-hidden="true" />
          <div class="cta__content">
            <div>
              <p class="cta__eyebrow">开始使用</p>
              <h2 class="cta__title">今天就把人机验证接入你的业务</h2>
              <p class="cta__desc">
                体验版免费，1 个应用、SLIDER / ROTATE 两种类型、每日 5000 次挑战，足够完成一次完整接入验证。
              </p>
            </div>
            <div class="cta__actions">
              <RouterLink
                v-if="!isAuthenticated"
                :to="{ name: 'register' }"
                class="ui-btn ui-btn--lg cta__button"
              >
                免费注册
                <ArrowRight :size="18" aria-hidden="true" />
              </RouterLink>
              <RouterLink v-else :to="{ name: 'overview' }" class="ui-btn ui-btn--lg cta__button">
                进入控制台
                <ArrowRight :size="18" aria-hidden="true" />
              </RouterLink>
              <a :href="`mailto:${supportEmail}`" class="cta__mail">联系平台支持</a>
            </div>
          </div>
          <ul class="cta__points">
            <li><CircleDollarSign :size="16" aria-hidden="true" />体验版永久免费</li>
            <li><Database :size="16" aria-hidden="true" />ticket 存你的 Redis</li>
            <li><ShieldCheck :size="16" aria-hidden="true" />一次性、绑定 IP / UA</li>
          </ul>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
/* ------------------------------- Hero ------------------------------- */
.hero {
  position: relative;
  padding-block: var(--space-3xl) var(--space-2xl);
  overflow: hidden;
}

.hero::before {
  content: '';
  position: absolute;
  inset: -20% -10% auto;
  height: 620px;
  background:
    radial-gradient(38rem 24rem at 12% 20%, rgba(91, 108, 255, 0.18), transparent 62%),
    radial-gradient(34rem 22rem at 88% 6%, rgba(124, 92, 255, 0.16), transparent 60%);
  pointer-events: none;
}

.hero__inner {
  position: relative;
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) minmax(0, 0.9fr);
  gap: var(--space-2xl);
  align-items: center;
}

.hero__copy {
  max-width: 620px;
}

.hero__eyebrow {
  gap: 8px;
}

.hero__title {
  margin-top: var(--space-lg);
  font-size: clamp(2.1rem, 1.4rem + 2.6vw, 3.5rem);
  line-height: 1.16;
  letter-spacing: -0.03em;
}

.hero__desc {
  margin-top: var(--space-lg);
  max-width: 54ch;
  color: var(--color-text-muted);
  font-size: var(--text-md);
  line-height: 1.8;
}

.hero__actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-md);
  margin-top: var(--space-xl);
}

.hero__cta {
  min-width: 168px;
}

.hero__points {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-sm) var(--space-lg);
  margin-top: var(--space-lg);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
}

.hero__points li {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.hero__points svg {
  color: var(--color-success);
  flex: none;
}

.hero__demo {
  display: flex;
  justify-content: flex-end;
}

.hero__stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-md);
  margin-top: var(--space-3xl);
  padding: var(--space-lg);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.72);
  box-shadow: var(--shadow-sm);
}

.hero__stat {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  padding-inline: var(--space-md);
  border-right: 1px solid var(--color-border);
}

.hero__stat:last-child {
  border-right: none;
}

.hero__stat-icon {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  flex: none;
  border-radius: var(--radius-sm);
  background: var(--brand-gradient-soft);
  color: var(--brand-600);
}

.hero__stat-value {
  font-family: var(--font-display);
  font-weight: 700;
  font-size: var(--text-lg);
  line-height: 1.2;
}

.hero__stat-label {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

/* ------------------------------ 能力区 ------------------------------ */
.features__head {
  max-width: 640px;
}

.features__grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-md);
  margin-top: var(--space-2xl);
}

.feature-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
  padding: var(--space-lg);
}

.feature-card__icon {
  display: grid;
  place-items: center;
  width: 44px;
  height: 44px;
  border-radius: var(--radius-md);
  background: var(--brand-gradient-soft);
  color: var(--brand-600);
  margin-bottom: var(--space-xs);
}

.feature-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-sm);
}

.feature-card__title {
  font-size: var(--text-md);
}

.feature-card__desc {
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.7;
}

.feature-card__type {
  margin-top: auto;
  padding-top: var(--space-sm);
  color: var(--color-text-subtle);
  font-size: 0.6875rem;
  letter-spacing: 0.06em;
}

.features__note {
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
  margin-top: var(--space-lg);
  padding: var(--space-md);
  border-radius: var(--radius-md);
  border: 1px dashed var(--color-border-strong);
  color: var(--color-text-muted);
  font-size: var(--text-xs);
  line-height: 1.7;
}

.features__note svg {
  flex: none;
  margin-top: 2px;
  color: var(--brand-500);
}

.features__note code {
  color: var(--color-text);
}

/* ------------------------------ 接入步骤 ------------------------------ */
.steps {
  background: linear-gradient(180deg, rgba(91, 108, 255, 0.035), rgba(255, 255, 255, 0));
}

.steps__head {
  max-width: 640px;
}

.steps__list {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-md);
  margin-top: var(--space-2xl);
  counter-reset: step;
}

.step-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
  padding: var(--space-lg);
  background: var(--color-surface);
}

.step-card__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--space-xs);
}

.step-card__index {
  color: var(--brand-500);
  font-size: var(--text-sm);
  font-weight: 600;
  letter-spacing: 0.08em;
}

.step-card__icon {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: var(--radius-sm);
  background: var(--brand-gradient-soft);
  color: var(--brand-600);
}

.step-card__title {
  font-size: var(--text-md);
}

.step-card__desc {
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.7;
  flex: 1;
}

.step-card__code {
  margin: 0;
  padding: var(--space-sm) var(--space-md);
  border-radius: var(--radius-sm);
  border: 1px solid rgba(91, 108, 255, 0.18);
  background: #14162b;
  color: #dfe3ff;
  font-family: var(--font-mono);
  font-size: 0.6875rem;
  line-height: 1.8;
  overflow-x: auto;
  white-space: pre;
}

.steps__foot {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-md);
  margin-top: var(--space-lg);
}

.steps__foot-hint {
  color: var(--color-text-subtle);
  font-size: var(--text-xs);
}

/* -------------------------------- CTA -------------------------------- */
.cta__panel {
  position: relative;
  overflow: hidden;
  padding: var(--space-2xl);
  border-radius: var(--radius-xl);
  background: #14162b;
  color: #fff;
}

.cta__glow {
  position: absolute;
  inset: 0;
  background:
    radial-gradient(34rem 22rem at 4% 0%, rgba(91, 108, 255, 0.5), transparent 62%),
    radial-gradient(30rem 20rem at 100% 100%, rgba(124, 92, 255, 0.4), transparent 60%);
  pointer-events: none;
}

.cta__content {
  position: relative;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-lg);
}

.cta__eyebrow {
  color: #a9b3ff;
  font-size: var(--text-xs);
  font-weight: 600;
  letter-spacing: 0.14em;
  text-transform: uppercase;
}

.cta__title {
  margin-top: var(--space-sm);
  color: #fff;
  font-size: clamp(1.5rem, 1.2rem + 1.2vw, 2.1rem);
}

.cta__desc {
  margin-top: var(--space-sm);
  max-width: 56ch;
  color: rgba(232, 235, 255, 0.72);
  font-size: var(--text-sm);
  line-height: 1.8;
}

.cta__actions {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: var(--space-sm);
}

.cta__button {
  background: #fff;
  color: #1b1e3d;
  border-color: #fff;
  font-weight: 600;
  box-shadow: 0 12px 28px rgba(0, 0, 0, 0.22);
}

.cta__button:hover {
  background: #f2f3ff;
  color: #1b1e3d;
}

.cta__mail {
  color: rgba(232, 235, 255, 0.72);
  font-size: var(--text-sm);
}

.cta__mail:hover {
  color: #fff;
}

.cta__points {
  position: relative;
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-md) var(--space-xl);
  margin-top: var(--space-xl);
  padding-top: var(--space-lg);
  border-top: 1px solid rgba(255, 255, 255, 0.12);
  color: rgba(232, 235, 255, 0.66);
  font-size: var(--text-xs);
}

.cta__points li {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

/* ----------------------------- 响应式 ----------------------------- */
@media (max-width: 1023.98px) {
  .hero__inner {
    grid-template-columns: 1fr;
  }

  .hero__demo {
    justify-content: flex-start;
  }

  .features__grid,
  .steps__list {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .hero__stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .hero__stat:nth-child(2) {
    border-right: none;
  }

  .hero__stat:nth-child(3),
  .hero__stat:nth-child(4) {
    padding-top: var(--space-md);
  }
}

@media (max-width: 640px) {
  .hero {
    padding-block: var(--space-2xl) var(--space-xl);
  }

  .hero__actions {
    flex-direction: column;
    align-items: stretch;
  }

  .hero__points {
    flex-direction: column;
    gap: var(--space-sm);
  }

  .features__grid,
  .steps__list {
    grid-template-columns: 1fr;
  }

  .hero__stats {
    margin-top: var(--space-2xl);
    padding: var(--space-md);
  }

  .hero__stat {
    border-right: none;
    padding-inline: 0;
  }

  .cta__panel {
    padding: var(--space-xl) var(--space-lg);
  }

  .cta__content {
    flex-direction: column;
    align-items: flex-start;
  }

  .cta__actions {
    width: 100%;
  }

  .cta__button {
    width: 100%;
  }
}
</style>
