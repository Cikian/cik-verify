<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { RouterLink } from 'vue-router'
import { ArrowLeft, Compass, Home } from 'lucide-vue-next'
import BrandLogo from '@/components/ui/BrandLogo.vue'
import { useSession } from '@/stores/session'

const { isAuthenticated, ensureSession } = useSession()

const consoleLink = computed(() => (isAuthenticated.value ? '/console' : '/login'))

onMounted(() => {
  void ensureSession().catch(() => undefined)
})
</script>

<template>
  <div class="not-found">
    <div class="not-found__card">
      <RouterLink to="/" class="not-found__brand" aria-label="返回 CikVerify 首页">
        <BrandLogo />
      </RouterLink>

      <p class="not-found__code mono" aria-hidden="true">404</p>
      <h1 class="not-found__title">页面不存在</h1>
      <p class="not-found__desc">
        你访问的页面可能已被移动、删除，或链接地址有误。
        可以返回首页，或进入控制台继续管理应用与用量。
      </p>

      <div class="not-found__actions">
        <RouterLink to="/" class="ui-btn ui-btn--primary">
          <Home :size="16" aria-hidden="true" />
          返回首页
        </RouterLink>
        <RouterLink :to="consoleLink" class="ui-btn ui-btn--secondary">
          <Compass :size="16" aria-hidden="true" />
          {{ isAuthenticated ? '进入控制台' : '登录控制台' }}
        </RouterLink>
      </div>

      <RouterLink to="/" class="not-found__back">
        <ArrowLeft :size="14" aria-hidden="true" />
        或者直接回到 CikVerify 首页
      </RouterLink>
    </div>
  </div>
</template>

<style scoped>
.not-found {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: var(--space-xl) var(--container-pad);
}

.not-found__card {
  width: 100%;
  max-width: 560px;
  padding: var(--space-2xl);
  border-radius: var(--radius-xl);
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  box-shadow: var(--shadow-lg);
  text-align: center;
}

.not-found__brand {
  display: inline-flex;
  color: inherit;
}

.not-found__code {
  margin-top: var(--space-xl);
  font-family: var(--font-mono);
  font-size: clamp(3.5rem, 2rem + 6vw, 5.5rem);
  font-weight: 600;
  line-height: 1;
  letter-spacing: -0.04em;
  background: var(--brand-gradient);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.not-found__title {
  margin-top: var(--space-sm);
  font-size: var(--text-2xl);
}

.not-found__desc {
  margin-top: var(--space-sm);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.8;
}

.not-found__actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: var(--space-sm);
  margin-top: var(--space-xl);
}

.not-found__back {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-top: var(--space-lg);
  color: var(--color-text-subtle);
  font-size: var(--text-xs);
}

@media (max-width: 560px) {
  .not-found__card {
    padding: var(--space-xl) var(--space-lg);
  }

  .not-found__actions {
    flex-direction: column;
  }

  .not-found__actions .ui-btn {
    width: 100%;
  }
}
</style>
