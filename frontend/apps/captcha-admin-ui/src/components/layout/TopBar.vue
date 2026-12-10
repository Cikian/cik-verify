<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { Menu, Moon, RefreshCw, Sun } from 'lucide-vue-next'
import ServiceStatus from './ServiceStatus.vue'
import { adminApi } from '@/api/admin'
import { toErrorDisplay } from '@/api/errors'
import { useOverviewStore } from '@/stores/overview'
import { pushToast } from '@/stores/toast'
import { useTheme } from '@/stores/theme'
import { formatTime } from '@/utils/format'

defineProps<{ navOpen: boolean }>()
const emit = defineEmits<{ 'toggle-nav': [] }>()

const route = useRoute()
const pageTitle = computed(() => (route.meta.title as string | undefined) ?? '管理控制台')

const { theme, toggleTheme } = useTheme()
const { refresh: refreshOverview } = useOverviewStore()

const reloading = ref(false)

async function onReload(): Promise<void> {
  if (reloading.value) return
  reloading.value = true
  try {
    const result = await adminApi.reload()
    pushToast({
      kind: 'success',
      title: '配置已重载',
      message: `MySQL 应用配置已重新加载：${result.appCount} 个应用 · ${formatTime(result.reloadedAt)}`,
    })
    await refreshOverview()
  } catch (error) {
    const display = toErrorDisplay(error)
    pushToast({ kind: 'error', title: display.title, message: display.message })
  } finally {
    reloading.value = false
  }
}
</script>

<template>
  <header class="top-bar">
    <div class="top-bar__left">
      <button
        type="button"
        class="ui-btn ui-btn--ghost ui-btn--icon top-bar__menu"
        data-nav-toggle
        aria-label="打开导航菜单"
        aria-controls="app-sidebar"
        :aria-expanded="navOpen"
        @click="emit('toggle-nav')"
      >
        <Menu :size="20" aria-hidden="true" />
      </button>
      <div class="top-bar__titles">
        <p class="top-bar__eyebrow">CikVerify 管理控制台</p>
        <h1 class="top-bar__title">{{ pageTitle }}</h1>
      </div>
    </div>

    <div class="top-bar__right">
      <ServiceStatus />

      <span class="top-bar__divider" aria-hidden="true" />

      <button
        type="button"
        class="ui-btn ui-btn--outline ui-btn--sm"
        :disabled="reloading"
        @click="onReload"
      >
        <RefreshCw :size="15" :class="{ spin: reloading }" aria-hidden="true" />
        <span class="top-bar__reload-label">{{ reloading ? '重载中…' : '重载配置' }}</span>
      </button>

      <button
        type="button"
        class="ui-btn ui-btn--ghost ui-btn--icon"
        :aria-label="theme === 'dark' ? '切换到浅色主题' : '切换到深色主题'"
        :aria-pressed="theme === 'dark'"
        :title="theme === 'dark' ? '切换到浅色主题' : '切换到深色主题'"
        @click="toggleTheme"
      >
        <Sun v-if="theme === 'dark'" :size="18" aria-hidden="true" />
        <Moon v-else :size="18" aria-hidden="true" />
      </button>
    </div>
  </header>
</template>

<style scoped>
.top-bar {
  position: sticky;
  top: 0;
  z-index: var(--z-header);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-md);
  min-height: var(--header-height);
  padding: var(--space-sm) var(--space-xl);
  background: var(--color-card);
  border-bottom: 1px solid var(--color-border);
  -webkit-backdrop-filter: blur(var(--glass-blur));
  backdrop-filter: blur(var(--glass-blur));
  box-shadow: var(--glass-highlight);
}

.top-bar__left,
.top-bar__right {
  display: flex;
  align-items: center;
  gap: var(--space-md);
  min-width: 0;
}

.top-bar__menu {
  display: none;
}

.top-bar__titles {
  min-width: 0;
}

.top-bar__eyebrow {
  font-size: 11px;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  color: var(--color-muted-foreground);
  white-space: nowrap;
}

.top-bar__title {
  font-size: var(--text-xl);
  line-height: 1.2;
  white-space: nowrap;
}

.top-bar__divider {
  width: 1px;
  height: 26px;
  background: var(--color-border);
  flex: none;
}

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 1023.98px) {
  .top-bar {
    padding-inline: var(--space-lg);
  }

  .top-bar__menu {
    display: inline-flex;
  }

  .top-bar__eyebrow {
    display: none;
  }
}

@media (max-width: 720px) {
  .top-bar {
    padding-inline: var(--space-md);
    gap: var(--space-sm);
  }

  .top-bar__right {
    gap: var(--space-sm);
  }

  .top-bar__divider,
  .top-bar__reload-label {
    display: none;
  }
}
</style>
