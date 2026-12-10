<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { RouterView } from 'vue-router'
import SideNav from '@/components/layout/SideNav.vue'
import TopBar from '@/components/layout/TopBar.vue'
import { adminApi } from '@/api/admin'
import { useMediaQuery } from '@/composables/useMediaQuery'
import { useAuth } from '@/stores/auth'
import { useOverviewStore } from '@/stores/overview'
import { pushToast } from '@/stores/toast'

const route = useRoute()
const router = useRouter()
const { logout } = useAuth()
const { refresh: refreshOverview, reset: resetOverview } = useOverviewStore()

const isMobile = useMediaQuery('(max-width: 1023.98px)')
const navOpen = ref(false)
const POLL_INTERVAL_MS = 60_000
let pollTimer: ReturnType<typeof setInterval> | null = null

function startPolling(): void {
  stopPolling()
  pollTimer = setInterval(() => {
    // 页面不可见时停止轮询，避免无意义请求
    if (!document.hidden) void refreshOverview()
  }, POLL_INTERVAL_MS)
}

function stopPolling(): void {
  if (pollTimer) clearInterval(pollTimer)
  pollTimer = null
}

function onVisibilityChange(): void {
  if (!document.hidden) void refreshOverview()
}

function focusablesInSidebar(): HTMLElement[] {
  const sidebar = document.getElementById('app-sidebar')
  if (!sidebar) return []
  return Array.from(
    sidebar.querySelectorAll<HTMLElement>(
      'a[href], button:not([disabled]), [tabindex]:not([tabindex="-1"])',
    ),
  ).filter((element) => element.getClientRects().length > 0)
}

function onWindowKeydown(event: KeyboardEvent): void {
  if (!navOpen.value) return
  if (event.key === 'Escape') {
    event.preventDefault()
    closeNav()
    return
  }
  if (event.key !== 'Tab' || !isMobile.value) return
  // 移动端抽屉打开时把 Tab 焦点限制在抽屉内，避免焦点落到被遮住的内容上
  const items = focusablesInSidebar()
  if (items.length === 0) return
  const first = items[0]
  const last = items[items.length - 1]
  const active = document.activeElement
  const inside = active instanceof Node && document.getElementById('app-sidebar')?.contains(active)
  if (event.shiftKey) {
    if (!inside || active === first) {
      event.preventDefault()
      last.focus()
    }
  } else if (!inside || active === last) {
    event.preventDefault()
    first.focus()
  }
}

function toggleNav(): void {
  if (navOpen.value) {
    closeNav()
    return
  }
  navOpen.value = true
  requestAnimationFrame(() => {
    document.querySelector<HTMLElement>('#app-sidebar a, #app-sidebar button')?.focus()
  })
}

function closeNav(restoreFocus = true): void {
  if (!navOpen.value) return
  navOpen.value = false
  if (restoreFocus) {
    requestAnimationFrame(() => {
      document.querySelector<HTMLElement>('[data-nav-toggle]')?.focus()
    })
  }
}

async function handleLogout(): Promise<void> {
  closeNav(false)
  // 先通知服务端销毁会话，失败也不阻断本地退出
  try {
    await adminApi.logout()
  } catch {
    // 忽略网络/会话已失效等情况
  }
  logout()
  resetOverview()
  pushToast({
    kind: 'info',
    title: '已退出登录',
    message: '服务端会话已销毁，本地登录状态已清除。',
  })
  void router.replace({ name: 'login' })
}

onMounted(() => {
  void refreshOverview()
  startPolling()
  document.addEventListener('visibilitychange', onVisibilityChange)
  window.addEventListener('keydown', onWindowKeydown)
})

onBeforeUnmount(() => {
  stopPolling()
  document.removeEventListener('visibilitychange', onVisibilityChange)
  window.removeEventListener('keydown', onWindowKeydown)
})

watch(
  () => route.fullPath,
  () => {
    if (navOpen.value) closeNav(false)
  },
)

// 窗口变宽（回到桌面布局）时收起抽屉，避免残留状态
watch(isMobile, (mobile) => {
  if (!mobile) navOpen.value = false
})
</script>

<template>
  <div class="layout">
    <a class="skip-link" href="#main-content">跳到主内容</a>

    <SideNav
      :open="navOpen"
      :inert="isMobile && !navOpen"
      @navigate="closeNav(false)"
      @logout="handleLogout"
      @close="closeNav()"
    />

    <div v-if="navOpen" class="layout__scrim" aria-hidden="true" @click="closeNav()" />

    <div class="layout__main" :inert="isMobile && navOpen ? true : undefined">
      <TopBar :nav-open="navOpen" @toggle-nav="toggleNav" />

      <main id="main-content" class="layout__content" tabindex="-1">
        <RouterView v-slot="{ Component }">
          <Transition name="page" mode="out-in">
            <component :is="Component" />
          </Transition>
        </RouterView>
      </main>

      <footer class="layout__footer">
        <span>CikVerify 管理控制台 · Admin API v1</span>
        <span class="layout__footer-dot" aria-hidden="true">·</span>
        <span>管理接口仅内网 / 独立端口暴露</span>
        <span class="layout__footer-dot" aria-hidden="true">·</span>
        <span>页面不加载第三方统计脚本</span>
      </footer>
    </div>
  </div>
</template>

<style scoped>
.layout {
  display: flex;
  min-height: 100vh;
  align-items: flex-start;
}

.layout__main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  min-height: 100vh;
}

.layout__content {
  flex: 1;
  width: 100%;
  max-width: 1440px;
  margin: 0 auto;
  padding: var(--space-lg) var(--space-xl) var(--space-2xl);
}

.layout__content:focus {
  outline: none;
}

.layout__footer {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: var(--space-sm);
  padding: var(--space-md) var(--space-xl) var(--space-lg);
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  border-top: 1px solid var(--color-border);
}

.layout__footer-dot {
  opacity: 0.6;
}

.layout__scrim {
  position: fixed;
  inset: 0;
  z-index: 29;
  background: var(--color-overlay);
  border: none;
}

.skip-link {
  position: fixed;
  top: -100px;
  left: var(--space-md);
  z-index: 100;
  padding: 10px 16px;
  border-radius: var(--radius-sm);
  background: var(--color-primary);
  color: var(--color-on-primary);
  font-weight: 600;
  text-decoration: none;
  transition: top var(--duration-fast) var(--ease-standard);
}

.skip-link:focus {
  top: var(--space-md);
  text-decoration: none;
}

.page-enter-active,
.page-leave-active {
  transition: opacity var(--duration-fast) var(--ease-standard),
    transform var(--duration-fast) var(--ease-standard);
}

.page-enter-from {
  opacity: 0;
  transform: translateY(4px);
}

.page-leave-to {
  opacity: 0;
}

@media (max-width: 1279.98px) {
  .layout__content {
    padding-inline: var(--space-lg);
  }
}

@media (max-width: 1023.98px) {
  .layout {
    display: block;
  }

  .layout__content {
    padding-top: var(--space-lg);
  }
}

@media (max-width: 720px) {
  .layout__content {
    padding-inline: var(--space-md);
    padding-bottom: var(--space-xl);
  }

  .layout__footer {
    padding-inline: var(--space-md);
    flex-direction: column;
    gap: var(--space-xs);
  }

  .layout__footer-dot {
    display: none;
  }
}
</style>
