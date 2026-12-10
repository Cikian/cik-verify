<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import {
  AppWindow,
  ArrowRight,
  Clock3,
  Eye,
  Plus,
  Power,
  Sparkles,
  TriangleAlert,
} from 'lucide-vue-next'
import AppCreateDialog from '@/components/apps/AppCreateDialog.vue'
import AppDetailDrawer from '@/components/apps/AppDetailDrawer.vue'
import ConfirmDialog from '@/components/ui/ConfirmDialog.vue'
import Pager from '@/components/ui/Pager.vue'
import SecretDialog from '@/components/ui/SecretDialog.vue'
import StatePanel from '@/components/ui/StatePanel.vue'
import TypeIcon from '@/components/ui/TypeIcon.vue'
import { toErrorDisplay } from '@/api/errors'
import {
  createApp as createAppApi,
  deleteApp,
  disableApp,
  enableApp,
  fetchApps,
  fetchUsage,
  renameApp,
  rotateSecret,
} from '@/api/portal'
import { captchaTypeLabel, type PortalApp, type UsageItem } from '@/api/types'
import { useSession } from '@/stores/session'
import { pushToast } from '@/stores/toast'
import { addDays, formatDateTime, formatNumber, toDateInputValue, todayDateInputValue } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const { plan, setAppCount } = useSession()

const apps = ref<PortalApp[]>([])
const loading = ref(true)
const error = ref('')

const createOpen = ref(false)
const creating = ref(false)
const createError = ref('')

const detailOpen = ref(false)
const selectedAppId = ref('')
const usage = ref<UsageItem[]>([])
const usageLoading = ref(false)
const usageError = ref('')
const actionBusy = ref(false)

const secretDialog = reactive({
  open: false,
  mode: 'create' as 'create' | 'rotate',
  appId: '',
  secret: '',
  createdAt: '',
  previousSecretExpiresAt: '',
})

const confirmState = reactive({
  open: false,
  kind: 'delete' as 'delete' | 'rotate',
  busy: false,
  title: '',
  description: '',
  confirmText: '',
  warning: '',
})

const maxApps = computed(() => plan.value?.maxApps ?? 1)
const limitReached = computed(() => apps.value.length >= maxApps.value)
const selectedApp = computed(() => apps.value.find((app) => app.appId === selectedAppId.value) ?? null)

/* ---- 应用列表分页（客户端） ---- */
const page = ref(1)
const pageSize = ref(6)
const pagedApps = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return apps.value.slice(start, start + pageSize.value)
})
watch(
  () => apps.value.length,
  () => {
    const maxPage = Math.max(1, Math.ceil(apps.value.length / pageSize.value))
    if (page.value > maxPage) page.value = maxPage
  },
)
function changePage(next: number): void {
  page.value = next
}
function changePageSize(next: number): void {
  pageSize.value = next
  page.value = 1
}

const confirmTone = computed(() => (confirmState.kind === 'delete' ? 'danger' : 'warning'))

function replaceApp(updated: PortalApp): void {
  apps.value = apps.value.map((app) => (app.appId === updated.appId ? updated : app))
}

function syncCount(): void {
  setAppCount(apps.value.length)
}

async function loadApps(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    apps.value = await fetchApps()
    syncCount()
  } catch (err) {
    error.value = toErrorDisplay(err).message
  } finally {
    loading.value = false
  }
}

async function loadUsage(appId: string): Promise<void> {
  usageLoading.value = true
  usageError.value = ''
  const to = todayDateInputValue()
  const from = toDateInputValue(addDays(new Date(), -13))
  try {
    const data = await fetchUsage(appId, from, to)
    usage.value = data.items
  } catch (err) {
    usageError.value = toErrorDisplay(err).message
  } finally {
    usageLoading.value = false
  }
}

function openCreate(): void {
  createError.value = ''
  if (limitReached.value) {
    pushToast({
      kind: 'warning',
      title: '应用数量已达套餐上限',
      message: `体验版最多创建 ${maxApps.value} 个应用；可删除不再使用的应用，目前专业版套餐正在规划，如您有需求，可以联系 support@cikian.cn。`,
    })
    return
  }
  createOpen.value = true
}

function closeCreate(): void {
  if (creating.value) return
  createOpen.value = false
  createError.value = ''
}

async function submitCreate(name: string): Promise<void> {
  if (creating.value) return
  creating.value = true
  createError.value = ''
  try {
    const data = await createAppApi(name)
    apps.value = [data.app, ...apps.value]
    syncCount()
    createOpen.value = false
    secretDialog.open = true
    secretDialog.mode = 'create'
    secretDialog.appId = data.app.appId
    secretDialog.secret = data.secret
    secretDialog.createdAt = data.app.createdAt
    secretDialog.previousSecretExpiresAt = ''
    pushToast({ kind: 'success', title: '应用创建成功', message: '请立即保存只展示一次的 appSecret。' })
  } catch (err) {
    const display = toErrorDisplay(err)
    createError.value = display.hint ? `${display.message} ${display.hint}` : display.message
  } finally {
    creating.value = false
  }
}

function closeSecretDialog(): void {
  secretDialog.open = false
  secretDialog.secret = ''
}

function openDetail(appId: string): void {
  selectedAppId.value = appId
  detailOpen.value = true
  usage.value = []
  usageError.value = ''
  if (route.query.app !== appId) {
    void router.replace({ query: { ...route.query, app: appId } })
  }
  void loadUsage(appId)
}

function closeDetail(): void {
  detailOpen.value = false
  selectedAppId.value = ''
  const query = { ...route.query }
  delete query.app
  void router.replace({ query })
}

async function toggleEnabled(target?: PortalApp): Promise<void> {
  const app = target ?? selectedApp.value
  if (!app || actionBusy.value) return
  actionBusy.value = true
  try {
    const updated = app.enabled ? await disableApp(app.appId) : await enableApp(app.appId)
    replaceApp(updated)
    pushToast({
      kind: 'success',
      title: updated.enabled ? '应用已启用' : '应用已停用',
      message: updated.enabled ? '现在可以继续使用该应用调用验证码接口。' : '停用期间该应用的接口调用会被拒绝。',
    })
  } catch (err) {
    const display = toErrorDisplay(err)
    pushToast({ kind: 'error', title: display.title, message: display.message })
  } finally {
    actionBusy.value = false
  }
}

async function submitRename(name: string): Promise<void> {
  const app = selectedApp.value
  if (!app || actionBusy.value) return
  actionBusy.value = true
  try {
    const updated = await renameApp(app.appId, name)
    replaceApp(updated)
    pushToast({ kind: 'success', title: '应用名称已更新' })
  } catch (err) {
    const display = toErrorDisplay(err)
    pushToast({ kind: 'error', title: display.title, message: display.message })
  } finally {
    actionBusy.value = false
  }
}

function askRotate(): void {
  const app = selectedApp.value
  if (!app) return
  confirmState.kind = 'rotate'
  confirmState.title = '轮换应用 Secret'
  confirmState.description = '将生成新的 appSecret，旧 secret 保留 7 天用于平滑切换。'
  confirmState.confirmText = '生成新 Secret'
  confirmState.warning = '新 secret 只展示一次，请提前准备好更新调用方。'
  confirmState.open = true
}

function askDelete(): void {
  const app = selectedApp.value
  if (!app) return
  confirmState.kind = 'delete'
  confirmState.title = '删除应用'
  confirmState.description = `应用「${app.name}」及其类型、配额配置会立即失效，且无法恢复。`
  confirmState.confirmText = '确认删除'
  confirmState.warning = '此操作不可撤销，调用该应用凭证的业务将立即失败。'
  confirmState.open = true
}

function closeConfirm(): void {
  if (confirmState.busy) return
  confirmState.open = false
}

async function runConfirm(): Promise<void> {
  const app = selectedApp.value
  if (!app || confirmState.busy) return
  confirmState.busy = true
  try {
    if (confirmState.kind === 'rotate') {
      const data = await rotateSecret(app.appId)
      secretDialog.open = true
      secretDialog.mode = 'rotate'
      secretDialog.appId = data.appId
      secretDialog.secret = data.secret
      secretDialog.createdAt = data.createdAt
      secretDialog.previousSecretExpiresAt = data.previousSecretExpiresAt
      pushToast({ kind: 'success', title: 'Secret 已轮换', message: '请立即保存新 secret 并更新调用方。' })
    } else {
      await deleteApp(app.appId)
      apps.value = apps.value.filter((item) => item.appId !== app.appId)
      syncCount()
      if (detailOpen.value) closeDetail()
      pushToast({ kind: 'info', title: '应用已删除', message: '该应用的凭证与配置已立即失效。' })
    }
    confirmState.open = false
  } catch (err) {
    const display = toErrorDisplay(err)
    pushToast({ kind: 'error', title: display.title, message: display.message })
  } finally {
    confirmState.busy = false
  }
}

function applyQuery(): void {
  if (route.query.create === '1') {
    const query = { ...route.query }
    delete query.create
    void router.replace({ query })
    openCreate()
  }
  const appId = typeof route.query.app === 'string' ? route.query.app : ''
  if (appId && !detailOpen.value) openDetail(appId)
}

onMounted(async () => {
  await loadApps()
  applyQuery()
})

watch(
  () => route.query.app,
  (appId) => {
    if (typeof appId === 'string' && appId && !detailOpen.value) {
      openDetail(appId)
    }
  },
)
</script>

<template>
  <div class="apps">
    <header class="apps__head">
      <div>
        <h2 class="apps__title">应用管理</h2>
        <p class="apps__desc">
          每个应用拥有独立的 appId / appSecret、允许类型与配额。secret 只在创建或轮换时展示一次。
        </p>
      </div>
      <div class="apps__head-actions">
        <span class="apps__count mono">{{ apps.length }} / {{ maxApps }}</span>
        <button type="button" class="ui-btn ui-btn--primary" @click="openCreate">
          <Plus :size="16" aria-hidden="true" />
          创建应用
        </button>
      </div>
    </header>

    <StatePanel
      :loading="loading"
      :error="error"
      :empty="!loading && !error && apps.length === 0"
      empty-title="还没有应用"
      empty-desc="创建第一个应用后，系统会生成 appId 并一次性展示 appSecret；随后即可按接入文档配置到你的后端。"
      min-height="260px"
      @retry="loadApps"
    >
      <template #empty-icon>
        <AppWindow :size="24" aria-hidden="true" />
      </template>
      <template #empty-action>
        <button type="button" class="ui-btn ui-btn--primary" @click="openCreate">
          <Plus :size="16" aria-hidden="true" />
          创建第一个应用
        </button>
      </template>

      <div class="apps__grid">
        <article v-for="app in pagedApps" :key="app.appId" class="app-card ui-card ui-card--interactive">
          <header class="app-card__head">
            <div class="app-card__title-line">
              <span class="app-card__icon" aria-hidden="true">
                <TypeIcon :type="app.defaultType" :size="20" />
              </span>
              <div class="app-card__title-main">
                <h3 class="app-card__name">{{ app.name }}</h3>
                <p class="app-card__id mono">{{ app.appId }}</p>
              </div>
            </div>
            <span class="ui-badge" :class="app.enabled ? 'ui-badge--success' : 'ui-badge--danger'">
              <span class="ui-dot" aria-hidden="true" />
              {{ app.enabled ? '已启用' : '已停用' }}
            </span>
          </header>

          <div class="app-card__types">
            <span v-for="type in app.allowedTypes" :key="type" class="ui-badge ui-badge--brand">
              {{ captchaTypeLabel(type) }}
            </span>
          </div>

          <div class="app-card__stats">
            <div class="app-card__stat">
              <p class="app-card__stat-label">今日挑战</p>
              <p class="app-card__stat-value mono">{{ formatNumber(app.usageToday.challenge) }}</p>
            </div>
            <div class="app-card__stat">
              <p class="app-card__stat-label">今日校验</p>
              <p class="app-card__stat-value mono">{{ formatNumber(app.usageToday.verify) }}</p>
            </div>
            <div class="app-card__stat">
              <p class="app-card__stat-label">Ticket TTL</p>
              <p class="app-card__stat-value mono">{{ app.ticketTtlSeconds }}s</p>
            </div>
          </div>

          <footer class="app-card__foot">
            <span class="app-card__updated">
              <Clock3 :size="13" aria-hidden="true" />
              更新于 {{ formatDateTime(app.updatedAt) }}
            </span>
            <div class="app-card__actions">
              <button
                type="button"
                class="ui-btn ui-btn--ghost ui-btn--sm"
                :disabled="actionBusy"
                @click="openDetail(app.appId)"
              >
                <Eye :size="15" aria-hidden="true" />
                详情
              </button>
              <button
                type="button"
                class="ui-btn ui-btn--sm"
                :class="app.enabled ? 'ui-btn--outline' : 'ui-btn--secondary'"
                :disabled="actionBusy"
                @click="toggleEnabled(app)"
              >
                <Power :size="15" aria-hidden="true" />
                {{ app.enabled ? '停用' : '启用' }}
              </button>
            </div>
          </footer>
        </article>
      </div>

      <Pager
        v-if="apps.length > 0"
        :page="page"
        :size="pageSize"
        :total="apps.length"
        :size-options="[6, 12, 24]"
        :disabled="actionBusy"
        @update:page="changePage"
        @update:size="changePageSize"
      />
    </StatePanel>

    <div v-if="!loading && apps.length > 0" class="apps__upgrade ui-card">
      <span class="apps__upgrade-icon" aria-hidden="true">
        <Sparkles :size="19" />
      </span>
      <div class="apps__upgrade-text">
        <p class="apps__upgrade-title">体验版已使用 {{ apps.length }} / {{ maxApps }} 个应用</p>
        <p class="apps__upgrade-desc">
          专业版将提供更多应用、更高配额与全部验证码类型，敬请期待；当前可删除不再使用的应用释放额度。
        </p>
      </div>
      <RouterLink :to="{ name: 'plan' }" class="ui-btn ui-btn--secondary ui-btn--sm">
        查看套餐
        <ArrowRight :size="14" aria-hidden="true" />
      </RouterLink>
    </div>

    <AppCreateDialog
      :open="createOpen"
      :busy="creating"
      :error="createError"
      :app-count="apps.length"
      :max-apps="maxApps"
      @close="closeCreate"
      @create="submitCreate"
    />

    <AppDetailDrawer
      :open="detailOpen"
      :app="selectedApp"
      :usage="usage"
      :usage-loading="usageLoading"
      :usage-error="usageError"
      :busy="actionBusy"
      @close="closeDetail"
      @toggle-enabled="toggleEnabled"
      @rename="submitRename"
      @rotate="askRotate"
      @delete="askDelete"
      @retry-usage="selectedApp && loadUsage(selectedApp.appId)"
    />

    <ConfirmDialog
      :open="confirmState.open"
      :title="confirmState.title"
      :description="confirmState.description"
      :confirm-text="confirmState.confirmText"
      :tone="confirmTone"
      :busy="confirmState.busy"
      :warning="confirmState.warning"
      @confirm="runConfirm"
      @cancel="closeConfirm"
    >
      <div v-if="confirmState.kind === 'rotate'" class="apps__confirm-note">
        <TriangleAlert :size="16" aria-hidden="true" />
        <span>轮换不会影响当前正在运行的验证码，但请在 7 天内完成调用方更新。</span>
      </div>
    </ConfirmDialog>

    <SecretDialog
      :open="secretDialog.open"
      :mode="secretDialog.mode"
      :app-id="secretDialog.appId"
      :secret="secretDialog.secret"
      :created-at="secretDialog.createdAt"
      :previous-secret-expires-at="secretDialog.previousSecretExpiresAt"
      @close="closeSecretDialog"
    />
  </div>
</template>

<style scoped>
.apps {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
}

.apps__head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
}

.apps__title {
  font-size: var(--text-2xl);
}

.apps__desc {
  margin-top: var(--space-xs);
  max-width: 70ch;
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.7;
}

.apps__head-actions {
  display: flex;
  align-items: center;
  gap: var(--space-md);
}

.apps__count {
  color: var(--color-text-muted);
  font-size: var(--text-sm);
}

.apps__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-md);
}

.app-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
  padding: var(--space-lg);
}

.app-card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
}

.app-card__title-line {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  min-width: 0;
}

.app-card__icon {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  flex: none;
  border-radius: var(--radius-sm);
  background: var(--brand-gradient-soft);
  color: var(--brand-600);
}

.app-card__title-main {
  min-width: 0;
}

.app-card__name {
  font-size: var(--text-md);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.app-card__id {
  color: var(--color-text-subtle);
  font-size: var(--text-xs);
}

.app-card__types {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.app-card__stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-sm);
  padding: var(--space-sm) var(--space-md);
  border-radius: var(--radius-sm);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
}

.app-card__stat-label {
  color: var(--color-text-muted);
  font-size: 0.6875rem;
}

.app-card__stat-value {
  margin-top: 2px;
  font-size: var(--text-sm);
  font-weight: 600;
}

.app-card__foot {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-sm);
  margin-top: auto;
  padding-top: var(--space-sm);
  border-top: 1px solid var(--color-border);
}

.app-card__updated {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: var(--color-text-subtle);
  font-size: var(--text-xs);
}

.app-card__actions {
  display: flex;
  gap: var(--space-xs);
}

.apps__upgrade {
  display: flex;
  align-items: center;
  gap: var(--space-md);
  padding: var(--space-md) var(--space-lg);
}

.apps__upgrade-icon {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  flex: none;
  border-radius: var(--radius-sm);
  background: var(--brand-gradient-soft);
  color: var(--brand-600);
}

.apps__upgrade-text {
  flex: 1;
  min-width: 0;
}

.apps__upgrade-title {
  font-weight: 600;
  font-size: var(--text-sm);
}

.apps__upgrade-desc {
  margin-top: 2px;
  color: var(--color-text-muted);
  font-size: var(--text-xs);
  line-height: 1.6;
}

.apps__confirm-note {
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
  color: var(--color-warning);
  font-size: var(--text-sm);
}

.apps__confirm-note svg {
  flex: none;
  margin-top: 2px;
}

@media (max-width: 1023.98px) {
  .apps__grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .apps__head-actions {
    width: 100%;
    justify-content: space-between;
  }

  .apps__upgrade {
    flex-wrap: wrap;
  }

  .apps__upgrade-text {
    flex-basis: calc(100% - 54px);
  }

  .apps__upgrade .ui-btn {
    width: 100%;
    justify-content: center;
  }
}
</style>
