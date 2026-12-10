<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import { Mail } from 'lucide-vue-next'
import BrandLogo from '@/components/ui/BrandLogo.vue'
import { useMeta } from '@/stores/meta'

const { meta } = useMeta()
const supportEmail = computed(() => meta.value.service.supportEmail || 'support@cikian.cn')
const year = new Date().getFullYear()
</script>

<template>
  <footer class="market-footer">
    <div class="container">
      <div class="market-footer__grid">
        <div class="market-footer__brand">
          <BrandLogo />
          <p class="market-footer__tagline">
            面向开发者的行为验证码服务。滑动拼图、旋转、还原、文字点选与工作量证明，
            5 分钟接入，按量防护。
          </p>
          <a class="market-footer__mail" :href="`mailto:${supportEmail}`">
            <Mail :size="15" aria-hidden="true" />
            {{ supportEmail }}
          </a>
        </div>

        <nav class="market-footer__col" aria-label="产品">
          <h3 class="market-footer__title">产品</h3>
          <RouterLink :to="{ path: '/', hash: '#features' }" class="market-footer__link">验证码能力</RouterLink>
          <RouterLink :to="{ path: '/', hash: '#pricing' }" class="market-footer__link">定价</RouterLink>
          <RouterLink :to="{ path: '/', hash: '#faq' }" class="market-footer__link">常见问题</RouterLink>
          <RouterLink :to="{ name: 'plan' }" class="market-footer__link">套餐与升级</RouterLink>
        </nav>

        <nav class="market-footer__col" aria-label="账号">
          <h3 class="market-footer__title">账号</h3>
          <RouterLink :to="{ name: 'register' }" class="market-footer__link">免费注册</RouterLink>
          <RouterLink :to="{ name: 'login' }" class="market-footer__link">登录</RouterLink>
          <RouterLink :to="{ name: 'forgot-password' }" class="market-footer__link">找回密码</RouterLink>
          <RouterLink :to="{ name: 'docs' }" class="market-footer__link">接入文档</RouterLink>
        </nav>

        <nav class="market-footer__col" aria-label="法律">
          <h3 class="market-footer__title">法律</h3>
          <RouterLink :to="{ name: 'terms' }" class="market-footer__link">用户协议</RouterLink>
          <RouterLink :to="{ name: 'privacy' }" class="market-footer__link">隐私政策</RouterLink>
        </nav>
      </div>

      <div class="market-footer__bottom">
        <span>© {{ year }} CikVerify · 行为验证码 SaaS</span>
        <span class="market-footer__dot" aria-hidden="true">·</span>
        <span>不加载第三方统计脚本</span>
        <span class="market-footer__dot" aria-hidden="true">·</span>
        <RouterLink :to="{ name: 'terms' }">用户协议</RouterLink>
        <RouterLink :to="{ name: 'privacy' }">隐私政策</RouterLink>
      </div>
    </div>
  </footer>
</template>

<style scoped>
.market-footer {
  border-top: 1px solid var(--color-border);
  background: rgba(255, 255, 255, 0.7);
  padding-block: var(--space-3xl) var(--space-xl);
}

.market-footer__grid {
  display: grid;
  grid-template-columns: 1.6fr repeat(3, 1fr);
  gap: var(--space-xl);
}

.market-footer__brand {
  max-width: 340px;
}

.market-footer__tagline {
  margin-top: var(--space-md);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.7;
}

.market-footer__mail {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-top: var(--space-md);
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
}

.market-footer__title {
  font-size: var(--text-sm);
  font-weight: 600;
  margin-bottom: var(--space-sm);
}

.market-footer__col {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.market-footer__link {
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  width: fit-content;
}

.market-footer__link:hover {
  color: var(--brand-700);
}

.market-footer__bottom {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-sm);
  margin-top: var(--space-2xl);
  padding-top: var(--space-lg);
  border-top: 1px solid var(--color-border);
  color: var(--color-text-subtle);
  font-size: var(--text-xs);
}

.market-footer__bottom a {
  color: var(--color-text-muted);
}

.market-footer__dot {
  opacity: 0.6;
}

@media (max-width: 1023.98px) {
  .market-footer__grid {
    grid-template-columns: 1fr 1fr;
    gap: var(--space-lg);
  }

  .market-footer__brand {
    grid-column: 1 / -1;
  }
}

@media (max-width: 640px) {
  .market-footer__grid {
    grid-template-columns: 1fr;
  }

  .market-footer__brand {
    max-width: none;
  }

  .market-footer__bottom {
    flex-direction: column;
    align-items: flex-start;
  }

  .market-footer__dot {
    display: none;
  }
}
</style>
