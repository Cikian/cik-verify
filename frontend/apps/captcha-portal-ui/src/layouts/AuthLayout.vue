<script setup lang="ts">
import { CheckCircle2, ShieldCheck, Sparkles, Timer } from 'lucide-vue-next'
import { RouterView } from 'vue-router'
import BrandLogo from '@/components/ui/BrandLogo.vue'

const bullets = [
  {
    icon: ShieldCheck,
    title: '行为风控 + 一次性 ticket',
    desc: '轨迹校验通过后签发一次性 ticket，后端消费后才放行业务。',
  },
  {
    icon: Timer,
    title: '5 分钟完成接入',
    desc: '后端引入 SDK、前端安装 @cikian/captcha-web，两步即可上线。',
  },
  {
    icon: Sparkles,
    title: '5 种验证码类型',
    desc: '滑动拼图、旋转、还原、文字点选与工作量证明，按场景选择。',
  },
]
</script>

<template>
  <div class="auth-layout">
    <a class="skip-link" href="#auth-main">跳到表单</a>

    <aside class="auth-layout__brand" aria-hidden="true">
      <div class="auth-layout__brand-inner">
        <RouterLink to="/" class="auth-layout__logo">
          <BrandLogo size="lg" subtitle="客户门户" />
        </RouterLink>

        <div class="auth-layout__pitch">
          <p class="auth-layout__eyebrow">行为验证码 SaaS</p>
          <h2 class="auth-layout__title">让每一次人机验证<br />都快速、安静、可信。</h2>
          <p class="auth-layout__desc">
            自助注册即可创建应用、获取 appId 与 secret，在控制台查看用量、轮换密钥并复制接入代码。
          </p>
        </div>

        <ul class="auth-layout__bullets">
          <li v-for="item in bullets" :key="item.title" class="auth-layout__bullet">
            <span class="auth-layout__bullet-icon">
              <component :is="item.icon" :size="18" />
            </span>
            <div>
              <p class="auth-layout__bullet-title">{{ item.title }}</p>
              <p class="auth-layout__bullet-desc">{{ item.desc }}</p>
            </div>
          </li>
        </ul>

        <p class="auth-layout__foot">
          <CheckCircle2 :size="14" />
          体验版免费：1 个应用，SLIDER / ROTATE，每日 5000 次挑战
        </p>
      </div>
    </aside>

    <main id="auth-main" class="auth-layout__main" tabindex="-1">
      <div class="auth-layout__mobile-brand">
        <RouterLink to="/" class="auth-layout__mobile-logo">
          <BrandLogo />
        </RouterLink>
      </div>
      <RouterView v-slot="{ Component }">
        <Transition name="page" mode="out-in">
          <component :is="Component" />
        </Transition>
      </RouterView>
    </main>
  </div>
</template>

<style scoped>
.auth-layout {
  display: grid;
  grid-template-columns: minmax(0, 0.95fr) minmax(0, 1.05fr);
  min-height: 100vh;
}

.auth-layout__brand {
  position: relative;
  overflow: hidden;
  background: #14162b;
  color: #fff;
  padding: var(--space-2xl) var(--space-xl);
  display: flex;
  align-items: center;
  justify-content: center;
}

.auth-layout__brand::before {
  content: '';
  position: absolute;
  inset: 0;
  background:
    radial-gradient(42rem 30rem at 12% 0%, rgba(91, 108, 255, 0.45), transparent 62%),
    radial-gradient(38rem 28rem at 100% 100%, rgba(124, 92, 255, 0.32), transparent 60%),
    radial-gradient(28rem 20rem at 60% 50%, rgba(91, 108, 255, 0.12), transparent 70%);
}

.auth-layout__brand::after {
  content: '';
  position: absolute;
  inset: 0;
  background-image: radial-gradient(rgba(255, 255, 255, 0.14) 1px, transparent 1px);
  background-size: 22px 22px;
  opacity: 0.35;
  mask-image: linear-gradient(to bottom, rgba(0, 0, 0, 0.9), transparent 85%);
}

.auth-layout__brand-inner {
  position: relative;
  z-index: 1;
  width: 100%;
  max-width: 480px;
  display: flex;
  flex-direction: column;
  gap: var(--space-2xl);
}

.auth-layout__logo {
  color: #fff;
}

.auth-layout__logo :deep(.brand__name) {
  color: #fff;
}

.auth-layout__logo :deep(.brand__subtitle) {
  color: rgba(255, 255, 255, 0.6);
}

.auth-layout__eyebrow {
  color: #a9b3ff;
  font-size: var(--text-xs);
  font-weight: 600;
  letter-spacing: 0.16em;
  text-transform: uppercase;
}

.auth-layout__title {
  margin-top: var(--space-md);
  font-size: clamp(1.75rem, 1.2rem + 1.6vw, 2.5rem);
  color: #fff;
  line-height: 1.25;
}

.auth-layout__desc {
  margin-top: var(--space-md);
  color: rgba(232, 235, 255, 0.72);
  font-size: var(--text-sm);
  line-height: 1.8;
}

.auth-layout__bullets {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
}

.auth-layout__bullet {
  display: flex;
  align-items: flex-start;
  gap: var(--space-md);
}

.auth-layout__bullet-icon {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  flex: none;
  border-radius: 11px;
  border: 1px solid rgba(255, 255, 255, 0.16);
  background: rgba(255, 255, 255, 0.08);
  color: #c3cbff;
}

.auth-layout__bullet-title {
  font-weight: 600;
  font-size: var(--text-sm);
  color: #fff;
}

.auth-layout__bullet-desc {
  margin-top: 2px;
  color: rgba(232, 235, 255, 0.6);
  font-size: var(--text-xs);
  line-height: 1.7;
}

.auth-layout__foot {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: rgba(232, 235, 255, 0.5);
  font-size: var(--text-xs);
}

.auth-layout__main {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: var(--space-2xl) var(--container-pad);
  background: var(--color-bg);
}

.auth-layout__main:focus {
  outline: none;
}

.auth-layout__mobile-brand {
  display: none;
  width: 100%;
  max-width: 440px;
  margin-bottom: var(--space-lg);
}

.auth-layout__mobile-logo {
  display: inline-flex;
  color: inherit;
}

@media (max-width: 1023.98px) {
  .auth-layout {
    grid-template-columns: 1fr;
  }

  .auth-layout__brand {
    display: none;
  }

  .auth-layout__main {
    justify-content: flex-start;
    padding-top: var(--space-xl);
    padding-bottom: var(--space-2xl);
    min-height: 100vh;
  }

  .auth-layout__mobile-brand {
    display: block;
  }
}

@media (max-width: 560px) {
  .auth-layout__main {
    padding-inline: var(--space-md);
    padding-top: var(--space-lg);
  }
}
</style>
