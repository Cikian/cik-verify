<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterView, useRoute, useRouter } from 'vue-router'
import ConsoleSidebar from '@/components/layout/ConsoleSidebar.vue'
import ConsoleTopbar from '@/components/layout/ConsoleTopbar.vue'
import { useMediaQuery } from '@/composables/useMediaQuery'
import { toErrorDisplay } from '@/api/errors'
import { logout as apiLogout } from '@/api/portal'
import { useSession } from '@/stores/session'
import { pushToast } from '@/stores/toast'

const route = useRoute()
const router = useRouter()
const { refresh, clearSession } = useSession()

const isMobile = useMediaQuery('(max-width: 1023.98px)')
const navOpen = ref(false)
const loggingOut = ref(false)

function focusablesInSidebar(): HTMLElement[] {
  const sidebar = document.getElementById('console-sidebar')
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
  const items = focusablesInSidebar()
  if (items.length === 0) return
  const first = items[0]
  const last = items[items.length - 1]
  const active = document.activeElement
  const sidebar = document.getElementById('console-sidebar')
  const inside = active instanceof Node && sidebar?.contains(active)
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

function openNav(): void {
  navOpen.value = true
  requestAnimationFrame(() => {
    document.querySelector<HTMLElement>('#console-sidebar a, #console-sidebar button')?.focus()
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

function toggleNav(): void {
  if (navOpen.value) closeNav()
  else openNav()
}

async function handleLogout(): Promise<void> {
  if (loggingOut.value) return
  loggingOut.value = true
  closeNav(false)
  try {
    await apiLogout()
  } catch {
    // 服务端不可达时仍然清理本地态，避免界面卡在已登录
  } finally {
    clearSession()
    loggingOut.value = false
    pushToast({ kind: 'info', title: '已退出登录', message: '会话 Cookie 已由服务端清除。' })
    void router.replace({ name: 'login' })
  }
}

onMounted(async () => {
  try {
    const ok = await refresh()
    if (!ok) {
      void router.replace({ name: 'login', query: { redirect: route.fullPath } })
    }
  } catch (error) {
    const display = toErrorDisplay(error)
    pushToast({ kind: 'error', title: display.title, message: display.message })
  }
  window.addEventListener('keydown', onWindowKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onWindowKeydown)
})

watch(
  () => route.fullPath,
  () => {
    if (navOpen.value) closeNav(false)
  },
)

watch(isMobile, (mobile) => {
  if (!mobile) navOpen.value = false
})
</script>

<template>
  <div class="console-layout">
    <a class="skip-link" href="#console-main">跳到主内容</a>

    <ConsoleSidebar
      :open="navOpen"
      :inert="isMobile && !navOpen"
      @navigate="closeNav(false)"
      @close="closeNav()"
      @logout="handleLogout"
    />

    <div v-if="navOpen" class="console-layout__scrim" aria-hidden="true" @click="closeNav()" />

    <div class="console-layout__body" :inert="isMobile && navOpen ? true : undefined">
      <ConsoleTopbar :nav-open="navOpen" @toggle-nav="toggleNav" />

      <main id="console-main" class="console-layout__content" tabindex="-1">
        <RouterView v-slot="{ Component }">
          <Transition name="page" mode="out-in">
            <component :is="Component" />
          </Transition>
        </RouterView>
      </main>

      <footer class="console-layout__footer">
        <span>CikVerify 客户控制台</span>
        <span aria-hidden="true">·</span>
        <span>需要帮助或者升级套餐，请联系 support@cikian.cn</span>
      </footer>
    </div>
  </div>
</template>

<style scoped>
.console-layout {
  display: flex;
  min-height: 100vh;
  align-items: flex-start;
}

.console-layout__body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  min-height: 100vh;
}

.console-layout__content {
  flex: 1;
  width: 100%;
  max-width: 1200px;
  margin: 0 auto;
  padding: var(--space-xl) var(--space-xl) var(--space-2xl);
}

.console-layout__content:focus {
  outline: none;
}

.console-layout__footer {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: var(--space-sm);
  padding: var(--space-md) var(--space-xl) var(--space-lg);
  color: var(--color-text-subtle);
  font-size: var(--text-xs);
  border-top: 1px solid var(--color-border);
}

.console-layout__scrim {
  position: fixed;
  inset: 0;
  z-index: calc(var(--z-sidebar) - 1);
  background: var(--color-overlay);
  border: none;
}

@media (max-width: 1023.98px) {
  .console-layout__content {
    padding: var(--space-lg) var(--space-md) var(--space-xl);
  }
}

@media (max-width: 640px) {
  .console-layout__footer {
    padding-inline: var(--space-md);
    flex-direction: column;
    gap: var(--space-xs);
  }

  .console-layout__footer span[aria-hidden='true'] {
    display: none;
  }
}
</style>
