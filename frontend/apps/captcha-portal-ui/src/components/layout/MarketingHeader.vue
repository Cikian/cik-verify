<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { ArrowRight, Menu, X } from 'lucide-vue-next'
import BrandLogo from '@/components/ui/BrandLogo.vue'
import { useSession } from '@/stores/session'

const { isAuthenticated } = useSession()
const mobileOpen = ref(false)

const navItems = [
  { label: '产品能力', hash: '#features' },
  { label: '接入步骤', hash: '#steps' },
  { label: '定价', hash: '#pricing' },
  { label: 'FAQ', hash: '#faq' },
]

function closeMobile(): void {
  mobileOpen.value = false
}

function onKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape' && mobileOpen.value) closeMobile()
}

onMounted(() => window.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))
</script>

<template>
  <header class="market-header">
    <div class="container market-header__inner">
      <RouterLink to="/" class="market-header__brand" aria-label="CikVerify 首页" @click="closeMobile">
        <BrandLogo />
      </RouterLink>

      <nav class="market-header__nav" aria-label="主导航">
        <RouterLink
          v-for="item in navItems"
          :key="item.hash"
          :to="{ path: '/', hash: item.hash }"
          class="market-header__link"
        >
          {{ item.label }}
        </RouterLink>
      </nav>

      <div class="market-header__actions">
        <template v-if="isAuthenticated">
          <RouterLink :to="{ name: 'overview' }" class="ui-btn ui-btn--primary ui-btn--sm">
            进入控制台
            <ArrowRight :size="15" aria-hidden="true" />
          </RouterLink>
        </template>
        <template v-else>
          <RouterLink :to="{ name: 'login' }" class="ui-btn ui-btn--ghost ui-btn--sm market-header__login">
            登录
          </RouterLink>
          <RouterLink :to="{ name: 'register' }" class="ui-btn ui-btn--primary ui-btn--sm">
            免费注册
            <ArrowRight :size="15" aria-hidden="true" />
          </RouterLink>
        </template>
      </div>

      <button
        type="button"
        class="market-header__menu"
        :aria-expanded="mobileOpen"
        aria-controls="marketing-mobile-nav"
        aria-label="打开导航菜单"
        @click="mobileOpen = !mobileOpen"
      >
        <X v-if="mobileOpen" :size="20" aria-hidden="true" />
        <Menu v-else :size="20" aria-hidden="true" />
      </button>
    </div>

    <div v-if="mobileOpen" id="marketing-mobile-nav" class="market-header__mobile">
      <div class="container market-header__mobile-inner">
        <RouterLink
          v-for="item in navItems"
          :key="item.hash"
          :to="{ path: '/', hash: item.hash }"
          class="market-header__mobile-link"
          @click="closeMobile"
        >
          {{ item.label }}
        </RouterLink>
        <div class="market-header__mobile-actions">
          <template v-if="isAuthenticated">
            <RouterLink :to="{ name: 'overview' }" class="ui-btn ui-btn--primary ui-btn--block" @click="closeMobile">
              进入控制台
            </RouterLink>
          </template>
          <template v-else>
            <RouterLink :to="{ name: 'login' }" class="ui-btn ui-btn--secondary ui-btn--block" @click="closeMobile">
              登录
            </RouterLink>
            <RouterLink :to="{ name: 'register' }" class="ui-btn ui-btn--primary ui-btn--block" @click="closeMobile">
              免费注册
            </RouterLink>
          </template>
        </div>
      </div>
    </div>
  </header>
</template>

<style scoped>
.market-header {
  position: sticky;
  top: 0;
  z-index: var(--z-header);
  border-bottom: 1px solid rgba(229, 232, 243, 0.7);
  background: rgba(255, 255, 255, 0.82);
  -webkit-backdrop-filter: blur(14px);
  backdrop-filter: blur(14px);
}

.market-header__inner {
  display: flex;
  align-items: center;
  gap: var(--space-lg);
  height: var(--header-height);
}

.market-header__brand {
  display: inline-flex;
  color: inherit;
}

.market-header__nav {
  display: flex;
  align-items: center;
  gap: var(--space-xs);
  margin-left: var(--space-lg);
}

.market-header__link {
  padding: 8px 12px;
  border-radius: var(--radius-sm);
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
  font-weight: 500;
  transition:
    background-color var(--duration-fast) var(--ease-standard),
    color var(--duration-fast) var(--ease-standard);
}

.market-header__link:hover {
  background: var(--brand-50);
  color: var(--brand-700);
  text-decoration: none;
}

.market-header__actions {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  margin-left: auto;
}

.market-header__login {
  color: var(--color-text-secondary);
}

.market-header__menu {
  display: none;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  margin-left: auto;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-surface);
  color: var(--color-text);
  cursor: pointer;
}

.market-header__mobile {
  border-top: 1px solid var(--color-border);
  background: var(--color-surface);
}

.market-header__mobile-inner {
  display: flex;
  flex-direction: column;
  gap: var(--space-xs);
  padding-block: var(--space-md);
}

.market-header__mobile-link {
  padding: 10px 4px;
  color: var(--color-text-secondary);
  font-weight: 500;
}

.market-header__mobile-actions {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
  margin-top: var(--space-sm);
}

@media (max-width: 900px) {
  .market-header__nav,
  .market-header__actions {
    display: none;
  }

  .market-header__menu {
    display: inline-flex;
  }
}
</style>
