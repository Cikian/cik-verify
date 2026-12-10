<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import {
  AppWindow,
  BarChart3,
  Images,
  LayoutDashboard,
  LogOut,
  Package,
  ScrollText,
  ShieldCheck,
  Users,
  X,
} from 'lucide-vue-next'
import { isMockEnabled } from '@/api/client'
import { useAuth } from '@/stores/auth'
import { useOverviewStore } from '@/stores/overview'

defineProps<{
  open: boolean
  inert: boolean
}>()

const emit = defineEmits<{ navigate: []; logout: []; close: [] }>()

const { data } = useOverviewStore()
const { adminName } = useAuth()

const version = computed(() => data.value?.version ?? '')
const mockMode = isMockEnabled()

const navItems = [
  { to: '/', label: '总览', icon: LayoutDashboard },
  { to: '/apps', label: '应用', icon: AppWindow },
  { to: '/resources', label: '资源', icon: Images },
  { to: '/users', label: '用户', icon: Users },
  { to: '/plans', label: '套餐', icon: Package },
  { to: '/audit', label: '审计', icon: ScrollText },
  { to: '/usage', label: '用量', icon: BarChart3 },
] as const
</script>

<template>
  <aside
    id="app-sidebar"
    class="side-nav"
    :class="{ 'side-nav--open': open }"
    :inert="inert || undefined"
    :aria-hidden="inert ? 'true' : undefined"
  >
    <div class="side-nav__brand">
      <svg class="side-nav__logo" viewBox="0 0 64 64" role="img" aria-label="CikVerify 管理控制台">
        <rect width="64" height="64" rx="14" fill="#1E293B" />
        <path
          d="M18 40V24a4 4 0 0 1 4-4h20a4 4 0 0 1 4 4v16a4 4 0 0 1-4 4H22a4 4 0 0 1-4-4Z"
          fill="none"
          stroke="#F8FAFC"
          stroke-width="3"
        />
        <path
          d="M24 33h8l4-5"
          fill="none"
          stroke="#22C55E"
          stroke-width="3"
          stroke-linecap="round"
          stroke-linejoin="round"
        />
        <circle cx="40" cy="28" r="3.5" fill="#22C55E" />
      </svg>
      <div class="side-nav__brand-text">
        <span class="side-nav__brand-name">Captcha</span>
        <span class="side-nav__brand-sub">管理控制台</span>
      </div>
      <button
        type="button"
        class="ui-btn ui-btn--ghost ui-btn--icon side-nav__close"
        aria-label="关闭导航菜单"
        @click="emit('close')"
      >
        <X :size="18" aria-hidden="true" />
      </button>
    </div>

    <nav class="side-nav__nav" aria-label="主导航">
      <RouterLink
        v-for="item in navItems"
        :key="item.to"
        :to="item.to"
        class="side-nav__link"
        active-class="side-nav__link--active"
        exact-active-class="side-nav__link--active"
        @click="emit('navigate')"
      >
        <component :is="item.icon" :size="18" aria-hidden="true" />
        <span>{{ item.label }}</span>
      </RouterLink>
    </nav>

    <div class="side-nav__foot">
      <p class="side-nav__security">
        <ShieldCheck :size="14" aria-hidden="true" />
        管理面仅内网 / 独立端口暴露
      </p>
      <p class="side-nav__hint">
        登录会话仅存于本次标签页（sessionStorage），关闭标签页即失效；不会写入 URL 或日志。
      </p>
      <p v-if="adminName" class="side-nav__account">
        当前账号：<span class="mono">{{ adminName }}</span>
      </p>
      <button type="button" class="ui-btn ui-btn--ghost side-nav__logout" @click="emit('logout')">
        <LogOut :size="16" aria-hidden="true" />
        退出登录
      </button>
      <p class="side-nav__version mono">
        Admin API v1<template v-if="version"> · {{ version }}</template>
      </p>
      <p v-if="mockMode" class="side-nav__mock">
        <span class="ui-badge ui-badge--warn">Mock 数据</span>
        <span>未连接真实管理服务端</span>
      </p>
    </div>
  </aside>
</template>

<style scoped>
.side-nav {
  width: var(--sidebar-width);
  flex: none;
  display: flex;
  flex-direction: column;
  gap: var(--space-xl);
  padding: var(--space-lg) var(--space-md);
  background: var(--color-card);
  border-right: 1px solid var(--color-border);
  -webkit-backdrop-filter: blur(var(--glass-blur));
  backdrop-filter: blur(var(--glass-blur));
  box-shadow: var(--glass-highlight);
}

.side-nav__brand {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  padding: 0 var(--space-sm);
}

.side-nav__logo {
  width: 36px;
  height: 36px;
  flex: none;
  border-radius: 10px;
}

.side-nav__brand-text {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.side-nav__close {
  display: none;
  margin-left: auto;
}

.side-nav__brand-name {
  font-family: var(--font-display);
  font-weight: 600;
  font-size: var(--text-lg);
  letter-spacing: -0.01em;
}

.side-nav__brand-sub {
  font-size: var(--text-xs);
  color: var(--color-muted-foreground);
}

.side-nav__nav {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.side-nav__link {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  padding: 10px 12px;
  border-radius: var(--radius-sm);
  border: 1px solid transparent;
  color: var(--color-muted-foreground);
  font-weight: 500;
  font-size: var(--text-sm);
  text-decoration: none;
  transition: background-color var(--duration-fast) var(--ease-standard),
    color var(--duration-fast) var(--ease-standard),
    border-color var(--duration-fast) var(--ease-standard);
}

.side-nav__link:hover {
  background: var(--color-muted);
  color: var(--color-foreground);
  text-decoration: none;
}

.side-nav__link--active {
  background: var(--status-up-bg);
  border-color: var(--status-up-border);
  color: var(--status-up);
}

.side-nav__foot {
  margin-top: auto;
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
  padding: var(--space-sm);
  border-top: 1px solid var(--color-border);
}

.side-nav__security {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--status-up);
  font-size: var(--text-xs);
  font-weight: 500;
}

.side-nav__hint {
  color: var(--color-muted-foreground);
  font-size: 11px;
  line-height: 1.5;
}

.side-nav__account {
  color: var(--color-foreground);
  font-size: 12px;
  overflow-wrap: anywhere;
}

.side-nav__logout {
  justify-content: flex-start;
  padding-left: 8px;
  padding-right: 8px;
  color: var(--color-muted-foreground);
}

.side-nav__version {
  color: var(--color-muted-foreground);
  font-size: 11px;
}

.side-nav__mock {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-xs);
  color: var(--color-muted-foreground);
  font-size: 11px;
}

@media (min-width: 1024px) {
  .side-nav {
    position: sticky;
    top: 0;
    height: 100vh;
    overflow-y: auto;
    border-radius: 0;
  }
}

@media (max-width: 1023.98px) {
  .side-nav {
    position: fixed;
    inset: 0 auto 0 0;
    z-index: var(--z-sidebar);
    width: min(280px, 84vw);
    transform: translateX(-102%);
    transition: transform var(--duration-base) var(--ease-standard);
    box-shadow: var(--shadow-xl);
    background: var(--color-card-solid);
    overflow-y: auto;
  }

  .side-nav--open {
    transform: translateX(0);
  }

  .side-nav__close {
    display: inline-flex;
  }
}
</style>
