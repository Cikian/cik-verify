<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import {
  AppWindow,
  BarChart3,
  BookOpen,
  LayoutDashboard,
  LogOut,
  Settings,
  Sparkles,
  X,
  type LucideIcon,
} from 'lucide-vue-next'
import BrandLogo from '@/components/ui/BrandLogo.vue'
import { useSession } from '@/stores/session'

withDefaults(defineProps<{ open: boolean; inert?: boolean }>(), { inert: false })

const emit = defineEmits<{ navigate: []; close: []; logout: [] }>()

const { user, plan } = useSession()

const items: { name: string; label: string; icon: LucideIcon }[] = [
  { name: 'overview', label: '概览', icon: LayoutDashboard },
  { name: 'apps', label: '应用管理', icon: AppWindow },
  { name: 'usage', label: '用量统计', icon: BarChart3 },
  { name: 'docs', label: '接入文档', icon: BookOpen },
  { name: 'plan', label: '套餐与升级', icon: Sparkles },
  { name: 'account', label: '账户设置', icon: Settings },
]

const initial = computed(() => (user.value?.nickname || user.value?.email || 'C').slice(0, 1).toUpperCase())
const dailyQuota = computed(() => plan.value?.quotas?.challengePerDay ?? 0)

function handleLogout(): void {
  emit('logout')
}
</script>

<template>
  <aside
    id="console-sidebar"
    class="sidebar"
    :class="{ 'sidebar--open': open }"
    :inert="inert ? true : undefined"
    aria-label="控制台导航"
  >
    <div class="sidebar__head">
      <RouterLink to="/console" class="sidebar__brand" @click="emit('navigate')">
        <BrandLogo subtitle="客户门户" />
      </RouterLink>
      <button type="button" class="sidebar__close" aria-label="关闭导航" @click="emit('close')">
        <X :size="18" aria-hidden="true" />
      </button>
    </div>

    <nav class="sidebar__nav" aria-label="主导航">
      <RouterLink
        v-for="item in items"
        :key="item.name"
        :to="{ name: item.name }"
        class="sidebar__link"
        :class="{ 'sidebar__link--active': $route.name === item.name }"
        @click="emit('navigate')"
      >
        <component :is="item.icon" :size="18" aria-hidden="true" />
        <span>{{ item.label }}</span>
      </RouterLink>
    </nav>

    <div class="sidebar__foot">
      <div class="sidebar__plan">
        <span class="sidebar__plan-label">当前套餐</span>
        <span class="ui-badge ui-badge--brand">{{ plan?.name || '体验版' }}</span>
        <p v-if="dailyQuota > 0" class="sidebar__plan-quota">
          每日 {{ dailyQuota.toLocaleString('zh-CN') }} 次挑战
        </p>
      </div>

      <div class="sidebar__user">
        <span class="sidebar__avatar" aria-hidden="true">{{ initial }}</span>
        <div class="sidebar__user-meta">
          <p class="sidebar__user-name">{{ user?.nickname || '—' }}</p>
          <p class="sidebar__user-email" :title="user?.email">{{ user?.email || '—' }}</p>
        </div>
        <button type="button" class="sidebar__logout" aria-label="退出登录" title="退出登录" @click="handleLogout">
          <LogOut :size="17" aria-hidden="true" />
        </button>
      </div>
    </div>
  </aside>
</template>

<style scoped>
.sidebar {
  position: sticky;
  top: 0;
  display: flex;
  flex-direction: column;
  width: var(--sidebar-width);
  height: 100vh;
  flex: none;
  padding: var(--space-lg) var(--space-md);
  border-right: 1px solid var(--color-border);
  background: rgba(255, 255, 255, 0.82);
  -webkit-backdrop-filter: blur(14px);
  backdrop-filter: blur(14px);
  z-index: var(--z-sidebar);
}

.sidebar__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-inline: var(--space-sm);
  margin-bottom: var(--space-xl);
}

.sidebar__brand {
  display: inline-flex;
  color: inherit;
}

.sidebar__close {
  display: none;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-surface);
  color: var(--color-text-muted);
  cursor: pointer;
}

.sidebar__nav {
  display: flex;
  flex-direction: column;
  gap: 2px;
  flex: 1;
  overflow-y: auto;
}

.sidebar__link {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-radius: var(--radius-sm);
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
  font-weight: 500;
  transition:
    background-color var(--duration-fast) var(--ease-standard),
    color var(--duration-fast) var(--ease-standard);
}

.sidebar__link:hover {
  background: var(--brand-50);
  color: var(--brand-700);
  text-decoration: none;
}

.sidebar__link--active {
  background: var(--brand-50);
  color: var(--brand-700);
  font-weight: 600;
  box-shadow: inset 2px 0 0 var(--brand-500);
}

.sidebar__foot {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
  margin-top: var(--space-lg);
}

.sidebar__plan {
  padding: var(--space-md);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface-muted);
}

.sidebar__plan-label {
  display: block;
  color: var(--color-text-subtle);
  font-size: 0.6875rem;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  margin-bottom: 6px;
}

.sidebar__plan-quota {
  margin-top: 8px;
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.sidebar__user {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  padding: var(--space-sm);
  border-radius: var(--radius-md);
  border: 1px solid var(--color-border);
  background: var(--color-surface);
}

.sidebar__avatar {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  flex: none;
  border-radius: 50%;
  background: var(--brand-gradient);
  color: #fff;
  font-weight: 600;
  font-size: var(--text-sm);
}

.sidebar__user-meta {
  min-width: 0;
  flex: 1;
}

.sidebar__user-name {
  font-size: var(--text-sm);
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sidebar__user-email {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sidebar__logout {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  flex: none;
  border: none;
  border-radius: var(--radius-xs);
  background: transparent;
  color: var(--color-text-muted);
  cursor: pointer;
  transition:
    background-color var(--duration-fast) var(--ease-standard),
    color var(--duration-fast) var(--ease-standard);
}

.sidebar__logout:hover {
  background: var(--color-danger-bg);
  color: var(--color-danger);
}

@media (max-width: 1023.98px) {
  .sidebar {
    position: fixed;
    inset: 0 auto 0 0;
    width: min(290px, 84vw);
    transform: translateX(-100%);
    transition: transform var(--duration-slow) var(--ease-standard);
    box-shadow: var(--shadow-xl);
    background: var(--color-surface);
    z-index: var(--z-sidebar);
  }

  .sidebar--open {
    transform: translateX(0);
  }

  .sidebar__close {
    display: inline-flex;
  }
}

@media (prefers-reduced-motion: reduce) {
  .sidebar {
    transition-duration: 0.001ms;
  }
}
</style>
