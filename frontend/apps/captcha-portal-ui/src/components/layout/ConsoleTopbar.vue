<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { Menu } from 'lucide-vue-next'
import { useSession } from '@/stores/session'
import { formatSessionRemaining } from '@/utils/format'

defineProps<{ navOpen: boolean }>()

const emit = defineEmits<{ 'toggle-nav': [] }>()

const route = useRoute()
const { plan, sessionExpiresAt } = useSession()

const title = computed(() => (typeof route.meta.title === 'string' ? route.meta.title : '控制台'))
const expiresText = computed(() => formatSessionRemaining(sessionExpiresAt.value))
const planName = computed(() => plan.value?.name || '体验版')
</script>

<template>
  <header class="console-topbar">
    <button
      type="button"
      class="console-topbar__menu"
      data-nav-toggle
      :aria-expanded="navOpen"
      aria-controls="console-sidebar"
      aria-label="打开导航菜单"
      @click="emit('toggle-nav')"
    >
      <Menu :size="20" aria-hidden="true" />
    </button>

    <div class="console-topbar__title-wrap">
      <p class="console-topbar__eyebrow">客户控制台</p>
      <h1 class="console-topbar__title">{{ title }}</h1>
    </div>

    <div class="console-topbar__meta">
      <span class="ui-badge ui-badge--brand">{{ planName }}</span>
      <span class="console-topbar__session">登录态 {{ expiresText }}过期</span>
    </div>
  </header>
</template>

<style scoped>
.console-topbar {
  position: sticky;
  top: 0;
  z-index: var(--z-header);
  display: flex;
  align-items: center;
  gap: var(--space-md);
  min-height: var(--header-height);
  padding: var(--space-sm) var(--space-xl);
  border-bottom: 1px solid var(--color-border);
  background: rgba(255, 255, 255, 0.82);
  -webkit-backdrop-filter: blur(14px);
  backdrop-filter: blur(14px);
}

.console-topbar__menu {
  display: none;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-surface);
  color: var(--color-text);
  cursor: pointer;
  flex: none;
}

.console-topbar__title-wrap {
  min-width: 0;
}

.console-topbar__eyebrow {
  color: var(--color-text-subtle);
  font-size: 0.625rem;
  letter-spacing: 0.14em;
  text-transform: uppercase;
}

.console-topbar__title {
  font-size: var(--text-xl);
  line-height: 1.2;
}

.console-topbar__meta {
  display: flex;
  align-items: center;
  gap: var(--space-md);
  margin-left: auto;
}

.console-topbar__session {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

@media (max-width: 1023.98px) {
  .console-topbar {
    padding-inline: var(--space-md);
  }

  .console-topbar__menu {
    display: inline-flex;
  }
}

@media (max-width: 560px) {
  .console-topbar__session {
    display: none;
  }
}
</style>
