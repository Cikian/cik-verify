<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  AppWindow,
  BarChart3,
  Eye,
  KeyRound,
  Pencil,
  Play,
  Plus,
  RefreshCw,
  RotateCcw,
  Square,
  Trash2,
} from 'lucide-vue-next'
import AppDetailDialog from '@/components/app/AppDetailDialog.vue'
import AppFormDialog from '@/components/app/AppFormDialog.vue'
import ConfirmDialog from '@/components/ui/ConfirmDialog.vue'
import ErrorState from '@/components/ui/ErrorState.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import SecretDialog from '@/components/ui/SecretDialog.vue'
import SkeletonBlock from '@/components/ui/SkeletonBlock.vue'
import TablePagination from '@/components/ui/TablePagination.vue'
import { adminApi } from '@/api/admin'
import { toErrorDisplay } from '@/api/errors'
import {
  appSourceLabel,
  captchaTypeLabel,
  type AdminApp,
  type CreateAppResult,
  type RotateSecretResult,
} from '@/api/types'
import { pushToast } from '@/stores/toast'
import { EMPTY_PLACEHOLDER, formatDate, formatNumber, formatTime } from '@/utils/format'

type ActionKind = 'enable' | 'disable' | 'rotate'

interface PendingAction {
  kind: ActionKind
  app: AdminApp
}

const router = useRouter()

const apps = ref<AdminApp[]>([])
const loading = ref(false)
const lastLoadedAt = ref<number | null>(null)
const errorTitle = ref('')
const errorMessage = ref('')
const errorHint = ref('')
const errorRetryable = ref(false)

const confirmOpen = ref(false)
const pendingAction = ref<PendingAction | null>(null)
const actionLoading = ref(false)
const busyAppId = ref<string | null>(null)

const secretOpen = ref(false)
const secretResult = ref<RotateSecretResult | null>(null)
const secretMode = ref<'create' | 'rotate'>('rotate')

const formOpen = ref(false)
const formMode = ref<'create' | 'edit'>('create')
const formApp = ref<AdminApp | null>(null)

const detailOpen = ref(false)
const detailAppId = ref('')

const deleteTarget = ref<AdminApp | null>(null)
const deleteConfirmText = ref('')
const deleteLoading = ref(false)

const keyword = ref('')
const sourceFilter = ref('')
const planFilter = ref('')
/** 套餐筛选中代表“未绑定套餐”的特殊值 */
const NO_PLAN_VALUE = '__none__'

const sourceOptions = [
  { value: '', label: '全部来源' },
  { value: 'ADMIN', label: '管理端创建' },
  { value: 'PORTAL', label: '客户门户创建' },
]

const planOptions = computed(() => {
  const codes = new Set<string>()
  for (const app of apps.value) {
    if (app.planCode) codes.add(app.planCode)
  }
  return [...codes].sort((left, right) => left.localeCompare(right))
})

const normalizedKeyword = computed(() => keyword.value.trim().toLowerCase())

const filteredApps = computed(() =>
  apps.value.filter((app) => {
    if (normalizedKeyword.value) {
      const haystack = [app.appId, app.name, app.ownerEmail ?? '', String(app.ownerUserId ?? '')]
        .join(' ')
        .toLowerCase()
      if (!haystack.includes(normalizedKeyword.value)) return false
    }
    if (sourceFilter.value && app.source !== sourceFilter.value) return false
    if (planFilter.value === NO_PLAN_VALUE) {
      if (app.planCode) return false
    } else if (planFilter.value && app.planCode !== planFilter.value) {
      return false
    }
    return true
  }),
)

const hasAnyApps = computed(() => apps.value.length > 0)
const hasApps = computed(() => filteredApps.value.length > 0)
const hasFilters = computed(
  () => normalizedKeyword.value !== '' || sourceFilter.value !== '' || planFilter.value !== '',
)
const enabledCount = computed(() => filteredApps.value.filter((app) => app.enabled).length)
const disabledCount = computed(() => filteredApps.value.length - enabledCount.value)

/* ---- 列表分页（客户端，按筛选结果分页） ---- */
const page = ref(1)
const pageSize = ref(10)
const pagedApps = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return filteredApps.value.slice(start, start + pageSize.value)
})
watch(
  () => [normalizedKeyword.value, sourceFilter.value, planFilter.value],
  () => {
    page.value = 1
  },
)
watch(
  () => filteredApps.value.length,
  (total) => {
    const maxPage = Math.max(1, Math.ceil(total / pageSize.value))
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
const lastLoadedText = computed(() => (lastLoadedAt.value ? formatTime(lastLoadedAt.value) : '尚未同步'))
const listUnavailable = computed(() => Boolean(errorTitle.value) && !hasAnyApps.value)
const deleteConfirmReady = computed(
  () => Boolean(deleteTarget.value) && deleteConfirmText.value.trim() === deleteTarget.value?.appId,
)

const confirmConfig = computed(() => {
  const pending = pendingAction.value
  if (!pending) return { title: '', description: '', confirmLabel: '确认', danger: false }
  if (pending.kind === 'enable') {
    return {
      title: '启用应用',
      description: `确认启用应用 ${pending.app.appId}？启用后业务请求可立即重新通过鉴权。`,
      confirmLabel: '确认启用',
      danger: false,
    }
  }
  if (pending.kind === 'disable') {
    return {
      title: '停用应用',
      description: `停用后，应用 ${pending.app.appId} 的所有业务请求都会被拒绝（HTTP 403 / 业务码 4030），直到重新启用。`,
      confirmLabel: '确认停用',
      danger: true,
    }
  }
  return {
    title: '轮换应用 Secret',
    description: `为应用 ${pending.app.appId} 生成新的 32 字节随机 secret，自动写入 MySQL 并立即生效；旧 secret 保留 7 天。`,
    confirmLabel: '生成新 Secret',
    danger: false,
  }
})

async function loadApps(options: { silent?: boolean } = {}): Promise<void> {
  if (loading.value) return
  loading.value = true
  if (!options.silent) {
    errorTitle.value = ''
    errorMessage.value = ''
    errorHint.value = ''
  }
  try {
    apps.value = await adminApi.listApps()
    lastLoadedAt.value = Date.now()
    errorTitle.value = ''
    errorMessage.value = ''
    errorHint.value = ''
  } catch (cause) {
    const display = toErrorDisplay(cause)
    errorTitle.value = display.title
    errorMessage.value = display.message
    errorHint.value = display.hint ?? ''
    errorRetryable.value = true
    if (!options.silent) {
      pushToast({ kind: 'error', title: display.title, message: display.message })
    }
  } finally {
    loading.value = false
  }
}

function openConfirm(kind: ActionKind, app: AdminApp): void {
  pendingAction.value = { kind, app }
  confirmOpen.value = true
}

function clearFilters(): void {
  keyword.value = ''
  sourceFilter.value = ''
  planFilter.value = ''
}

/** 归属用户展示：邮箱优先，其次用户 ID；管理端直接创建的显示说明文案 */
function ownerText(app: AdminApp): string {
  if (app.ownerEmail) return app.ownerEmail
  if (app.ownerUserId !== null) return `用户 #${app.ownerUserId}`
  return '管理端直接创建'
}

function sourceBadgeClass(source: string): string {
  if (source === 'PORTAL') return 'ui-badge--up'
  if (source === 'ADMIN') return ''
  return 'ui-badge--warn'
}

function cancelConfirm(): void {
  if (actionLoading.value) return
  confirmOpen.value = false
  pendingAction.value = null
}

function closeSecret(): void {
  // 关闭后不再在内存中保留 secret：先关闭弹窗，再清空结果
  secretOpen.value = false
  secretResult.value = null
}

async function runAction(): Promise<void> {
  const pending = pendingAction.value
  if (!pending || actionLoading.value) return
  actionLoading.value = true
  busyAppId.value = pending.app.appId
  try {
    if (pending.kind === 'enable' || pending.kind === 'disable') {
      const result =
        pending.kind === 'enable'
          ? await adminApi.enableApp(pending.app.appId)
          : await adminApi.disableApp(pending.app.appId)
      confirmOpen.value = false
      pendingAction.value = null
      if (result.persisted) {
        pushToast({
          kind: 'success',
          title: result.enabled ? '应用已启用' : '应用已停用',
          message: `${result.appId} 的启停状态已写入 MySQL 并立即生效。`,
        })
      } else {
        pushToast({
          kind: 'warning',
          title: result.enabled ? '应用已启用（未持久化）' : '应用已停用（未持久化）',
          message: `${result.appId} 仅在内存生效；服务端未确认写入数据库，重载后可能恢复原状态。`,
        })
      }
      await loadApps({ silent: true })
      return
    }

    const result = await adminApi.rotateSecret(pending.app.appId)
    confirmOpen.value = false
    pendingAction.value = null
    secretMode.value = 'rotate'
    secretResult.value = result
    secretOpen.value = true
  } catch (cause) {
    confirmOpen.value = false
    pendingAction.value = null
    const display = toErrorDisplay(cause)
    pushToast({ kind: 'error', title: display.title, message: display.message })
  } finally {
    actionLoading.value = false
    busyAppId.value = null
  }
}

function goToUsage(app: AdminApp): void {
  void router.push({ name: 'usage', query: { app: app.appId } })
}

function openCreateApp(): void {
  formMode.value = 'create'
  formApp.value = null
  formOpen.value = true
}

function openEditApp(app: AdminApp): void {
  formMode.value = 'edit'
  formApp.value = app
  formOpen.value = true
}

function closeForm(): void {
  formOpen.value = false
  formApp.value = null
}

function openDetail(app: AdminApp): void {
  detailAppId.value = app.appId
  detailOpen.value = true
}

function closeDetail(): void {
  detailOpen.value = false
}

function editFromDetail(app: AdminApp): void {
  detailOpen.value = false
  openEditApp(app)
}

async function handleCreated(result: CreateAppResult): Promise<void> {
  closeForm()
  secretMode.value = 'create'
  secretResult.value = {
    appId: result.app.appId,
    secret: result.secret,
    secretType: 'current',
    createdAt: new Date().toISOString(),
    previousSecretExpiresAt: null,
  }
  secretOpen.value = true
  pushToast({
    kind: 'success',
    title: '应用已创建',
    message: `${result.app.appId} 已写入 MySQL；请立即保存一次性初始 Secret。`,
  })
  await loadApps({ silent: true })
}

async function handleSaved(updated: AdminApp): Promise<void> {
  closeForm()
  pushToast({
    kind: 'success',
    title: '应用已更新',
    message: `${updated.appId} 的配置已写入 MySQL 并生效。`,
  })
  await loadApps({ silent: true })
}

function requestDeleteApp(app: AdminApp): void {
  deleteTarget.value = app
  deleteConfirmText.value = ''
}

function cancelDeleteApp(): void {
  if (deleteLoading.value) return
  deleteTarget.value = null
  deleteConfirmText.value = ''
}

async function confirmDeleteApp(): Promise<void> {
  const target = deleteTarget.value
  if (!target || deleteLoading.value || !deleteConfirmReady.value) return
  deleteLoading.value = true
  try {
    await adminApi.deleteApp(target.appId)
    pushToast({
      kind: 'success',
      title: '应用已删除',
      message: `${target.appId} 的 MySQL 配置与密钥记录已删除；使用该应用的请求将不再通过鉴权。`,
    })
    if (detailAppId.value === target.appId) closeDetail()
    deleteTarget.value = null
    deleteConfirmText.value = ''
    await loadApps({ silent: true })
  } catch (cause) {
    const display = toErrorDisplay(cause)
    pushToast({ kind: 'error', title: display.title, message: display.message })
  } finally {
    deleteLoading.value = false
  }
}

onMounted(() => {
  void loadApps()
})
</script>

<template>
  <div class="page">
    <div class="page__head">
      <div>
        <h2 class="page__title">应用管理</h2>
        <p class="page__desc">
          管理应用状态与密钥；启停与 Secret 轮换会直接写入服务端 MySQL，无需手工修改配置文件。应用名称、归属用户、来源与套餐来自客户门户扩展字段。
          <span class="page__updated">最近同步 {{ lastLoadedText }}</span>
        </p>
      </div>
      <div class="page__head-actions">
        <span class="page__counts">
          显示 {{ formatNumber(filteredApps.length) }} / {{ formatNumber(apps.length) }} 个 · 启用
          {{ formatNumber(enabledCount) }} · 停用 {{ formatNumber(disabledCount) }}
        </span>
        <button
          type="button"
          class="ui-btn ui-btn--outline ui-btn--sm"
          :disabled="loading"
          @click="loadApps()"
        >
          <RefreshCw :size="15" :class="{ spin: loading }" aria-hidden="true" />
          {{ loading ? '刷新中…' : '刷新列表' }}
        </button>
        <button type="button" class="ui-btn ui-btn--primary ui-btn--sm" @click="openCreateApp">
          <Plus :size="15" aria-hidden="true" />
          新增应用
        </button>
      </div>
    </div>

    <form class="ui-toolbar" role="search" @submit.prevent>
      <div class="ui-toolbar__field ui-toolbar__field--grow">
        <label class="ui-label" for="app-filter-keyword">关键词</label>
        <input
          id="app-filter-keyword"
          v-model="keyword"
          class="ui-input"
          type="search"
          autocomplete="off"
          placeholder="搜索应用名称 / appId / 归属邮箱"
        />
      </div>

      <div class="ui-toolbar__field ui-toolbar__field--sm">
        <label class="ui-label" for="app-filter-source">来源</label>
        <select id="app-filter-source" v-model="sourceFilter" class="ui-select">
          <option v-for="option in sourceOptions" :key="option.value" :value="option.value">
            {{ option.label }}
          </option>
        </select>
      </div>

      <div class="ui-toolbar__field ui-toolbar__field--sm">
        <label class="ui-label" for="app-filter-plan">套餐</label>
        <select id="app-filter-plan" v-model="planFilter" class="ui-select">
          <option value="">全部套餐</option>
          <option v-for="code in planOptions" :key="code" :value="code">{{ code }}</option>
          <option :value="NO_PLAN_VALUE">未绑定套餐</option>
        </select>
      </div>

      <div class="ui-toolbar__actions">
        <button
          type="button"
          class="ui-btn ui-btn--outline ui-btn--sm"
          :disabled="!hasFilters"
          @click="clearFilters"
        >
          <RotateCcw :size="14" aria-hidden="true" />
          清空筛选
        </button>
      </div>

      <p class="ui-toolbar__hint">
        按应用名称、appId、归属邮箱与来源 / 套餐即时筛选（客户端过滤，不额外请求接口）。
      </p>
    </form>

    <ErrorState
      v-if="errorTitle && !listUnavailable && hasApps"
      :title="errorTitle"
      :message="errorMessage"
      :hint="errorHint"
      :retryable="errorRetryable"
      :retrying="loading"
      @retry="loadApps()"
    />

    <section class="ui-card" aria-labelledby="apps-table-title">
      <div class="ui-card__header">
        <div>
          <h3 id="apps-table-title" class="ui-card__title">应用列表</h3>
          <p class="ui-card__desc">密钥仅展示配置状态；Secret 明文只能通过轮换操作一次性获取。</p>
        </div>
      </div>

      <div class="ui-card__body">
        <div v-if="loading && !hasAnyApps" class="table-skeleton" aria-busy="true" aria-label="应用列表加载中">
          <SkeletonBlock height="40px" />
          <SkeletonBlock v-for="index in 5" :key="index" height="52px" />
        </div>

        <ErrorState
          v-else-if="listUnavailable"
          :title="errorTitle"
          :message="errorMessage"
          :hint="errorHint"
          :retryable="errorRetryable"
          :retrying="loading"
          @retry="loadApps()"
        />

        <EmptyState
          v-else-if="!hasApps"
          :title="hasAnyApps ? '没有符合条件的应用' : '暂无应用'"
          :description="
            hasAnyApps
              ? '请调整关键词、来源或套餐筛选后重试；也可以清空筛选查看全部应用。'
              : '服务端数据库中还没有应用。完成应用初始化或新增后，点击「刷新列表」加载。'
          "
        >
          <button
            v-if="hasAnyApps"
            type="button"
            class="ui-btn ui-btn--outline ui-btn--sm"
            @click="clearFilters"
          >
            <RotateCcw :size="14" aria-hidden="true" />
            清空筛选
          </button>
          <button v-else type="button" class="ui-btn ui-btn--outline ui-btn--sm" @click="loadApps()">
            <RefreshCw :size="14" aria-hidden="true" />
            重新加载
          </button>
        </EmptyState>

        <div v-else class="ui-table-wrap" :aria-busy="loading">
          <table class="ui-table apps-table">
            <caption class="sr-only">
              应用列表，包含名称、归属用户、来源、套餐、状态、允许类型、配额与密钥状态
            </caption>
            <colgroup>
              <col class="apps-col--name" />
              <col class="apps-col--appid" />
              <col class="apps-col--owner" />
              <col class="apps-col--source" />
              <col class="apps-col--plan" />
              <col class="apps-col--status" />
              <col class="apps-col--types" />
              <col class="apps-col--quota" />
              <col class="apps-col--secret" />
              <col class="apps-col--actions" />
            </colgroup>
            <thead>
              <tr>
                <th scope="col">应用名称</th>
                <th scope="col">应用 ID</th>
                <th scope="col">归属用户</th>
                <th scope="col">来源</th>
                <th scope="col">套餐</th>
                <th scope="col">状态</th>
                <th scope="col">允许类型 / 默认</th>
                <th scope="col">配额</th>
                <th scope="col">Secret</th>
                <th scope="col" class="apps-table__actions-head">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="app in pagedApps" :key="app.appId" :class="{ 'apps-table__row--disabled': !app.enabled }">
                <td class="app-name-cell" :title="app.name || app.appId">{{ app.name || app.appId }}</td>
                <th scope="row" class="apps-table__appid mono">{{ app.appId }}</th>
                <td class="owner-cell" :title="ownerText(app)">
                  <span v-if="app.ownerEmail" class="mono">{{ app.ownerEmail }}</span>
                  <span v-else class="owner-cell__muted">{{ ownerText(app) }}</span>
                </td>
                <td>
                  <span class="ui-badge" :class="sourceBadgeClass(app.source)">
                    {{ appSourceLabel(app.source) }}
                  </span>
                </td>
                <td class="mono plan-cell">{{ app.planCode || EMPTY_PLACEHOLDER }}</td>
                <td>
                  <span class="ui-badge" :class="app.enabled ? 'ui-badge--up' : 'ui-badge--down'">
                    <span class="ui-dot" aria-hidden="true" />
                    {{ app.enabled ? '启用' : '停用' }}
                  </span>
                </td>
                <td class="types-cell">
                  <span class="type-chips">
                    <span
                      v-for="type in app.allowedTypes"
                      :key="type"
                      class="type-chip"
                      :title="type"
                    >
                      {{ captchaTypeLabel(type) }}
                    </span>
                  </span>
                  <span class="types-cell__default">默认：{{ captchaTypeLabel(app.defaultType) }}</span>
                </td>
                <td class="quota-cell">
                  <span>挑战 <span class="mono">{{ formatNumber(app.quotas.challengePerMinute) }}</span>/分</span>
                  <span>校验 <span class="mono">{{ formatNumber(app.quotas.verifyPerMinute) }}</span>/分</span>
                  <span>挑战 <span class="mono">{{ formatNumber(app.quotas.challengePerDay) }}</span>/天</span>
                </td>
                <td>
                  <div class="secret-cell">
                    <span class="ui-badge" :class="app.secretConfigured ? 'ui-badge--up' : 'ui-badge--warn'">
                      {{ app.secretConfigured ? '已配置' : '未配置' }}
                    </span>
                    <span class="secret-cell__meta mono">
                      {{
                        app.previousSecretActiveUntil
                          ? `旧密钥至 ${formatDate(app.previousSecretActiveUntil)}`
                          : '无过渡密钥'
                      }}
                    </span>
                  </div>
                </td>
                <td>
                  <div class="ui-table__actions">
                    <button
                      v-if="app.enabled"
                      type="button"
                      class="ui-btn ui-btn--outline ui-btn--sm"
                      :disabled="busyAppId === app.appId"
                      :aria-label="`停用应用 ${app.appId}`"
                      @click="openConfirm('disable', app)"
                    >
                      <Square :size="13" aria-hidden="true" />
                      停用
                    </button>
                    <button
                      v-else
                      type="button"
                      class="ui-btn ui-btn--outline ui-btn--sm"
                      :disabled="busyAppId === app.appId"
                      :aria-label="`启用应用 ${app.appId}`"
                      @click="openConfirm('enable', app)"
                    >
                      <Play :size="13" aria-hidden="true" />
                      启用
                    </button>
                    <button
                      type="button"
                      class="ui-btn ui-btn--ghost ui-btn--sm"
                      :disabled="busyAppId === app.appId"
                      :aria-label="`轮换应用 ${app.appId} 的 Secret`"
                      @click="openConfirm('rotate', app)"
                    >
                      <KeyRound :size="13" aria-hidden="true" />
                      轮换
                    </button>
                    <button
                      type="button"
                      class="ui-btn ui-btn--ghost ui-btn--icon ui-btn--sm app-row-icon"
                      :aria-label="`查看应用 ${app.appId} 的详情`"
                      title="查看详情"
                      @click="openDetail(app)"
                    >
                      <Eye :size="15" aria-hidden="true" />
                    </button>
                    <button
                      type="button"
                      class="ui-btn ui-btn--ghost ui-btn--icon ui-btn--sm app-row-icon"
                      :aria-label="`编辑应用 ${app.appId}`"
                      title="编辑"
                      @click="openEditApp(app)"
                    >
                      <Pencil :size="15" aria-hidden="true" />
                    </button>
                    <button
                      type="button"
                      class="ui-btn ui-btn--ghost ui-btn--icon ui-btn--sm app-row-icon"
                      :aria-label="`查看应用 ${app.appId} 的用量`"
                      title="查看用量"
                      @click="goToUsage(app)"
                    >
                      <BarChart3 :size="15" aria-hidden="true" />
                    </button>
                    <button
                      type="button"
                      class="ui-btn ui-btn--ghost ui-btn--icon ui-btn--sm app-row-icon app-row-icon--danger"
                      :disabled="busyAppId === app.appId"
                      :aria-label="`删除应用 ${app.appId}`"
                      title="删除应用"
                      @click="requestDeleteApp(app)"
                    >
                      <Trash2 :size="15" aria-hidden="true" />
                    </button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <TablePagination
          v-if="hasApps"
          :page="page"
          :size="pageSize"
          :total="filteredApps.length"
          :disabled="loading"
          @update:page="changePage"
          @update:size="changePageSize"
        />

        <p class="table-hint">
          <AppWindow :size="14" aria-hidden="true" />
          停用/启用会立即写入 MySQL 并生效；persisted=false 表示服务端未确认持久化（仅内存生效，重载后可能恢复）。
        </p>
      </div>
    </section>

    <ConfirmDialog
      :open="confirmOpen"
      :title="confirmConfig.title"
      :description="confirmConfig.description"
      :confirm-label="confirmConfig.confirmLabel"
      :danger="confirmConfig.danger"
      :loading="actionLoading"
      @confirm="runAction"
      @cancel="cancelConfirm"
    >
      <template v-if="pendingAction?.kind === 'rotate'">
        <div class="rotate-notice">
          <p class="rotate-notice__title">轮换会自动写入服务端数据库：</p>
          <ol class="rotate-notice__list">
            <li>新 secret 只在本次响应中返回一次，关闭弹窗后无法再次查看。</li>
            <li>服务端会立即写入 MySQL 并生效；旧 secret 继续保留 7 天，供调用方平滑切换。</li>
            <li>
              请在 7 天内把新 secret 更新到所有调用方（下游 SDK 的 <code>app-secret</code> / 环境变量），
              无需手工修改 <code>apps.yml</code> 或点击「重载配置」。
            </li>
          </ol>
        </div>
      </template>
    </ConfirmDialog>

    <ConfirmDialog
      :open="Boolean(deleteTarget)"
      title="删除应用"
      description="删除操作不可恢复，请谨慎确认。"
      confirm-label="确认删除"
      danger
      :loading="deleteLoading"
      :confirm-disabled="!deleteConfirmReady"
      @cancel="cancelDeleteApp"
      @confirm="confirmDeleteApp"
    >
      <div class="delete-app">
        <p>
          确认删除应用 <strong class="mono">{{ deleteTarget?.appId }}</strong>？
        </p>
        <p class="delete-app__warning">
          将同时删除 MySQL 中的应用配置与密钥记录，不可恢复；使用该应用的业务请求会立即无法通过鉴权。
        </p>
        <label class="ui-label" for="delete-app-confirm">请输入 appId 以确认删除</label>
        <input
          id="delete-app-confirm"
          v-model="deleteConfirmText"
          class="ui-input mono"
          type="text"
          data-autofocus
          autocomplete="off"
          spellcheck="false"
          :placeholder="deleteTarget?.appId"
          :disabled="deleteLoading"
          @keyup.enter="confirmDeleteApp"
        />
        <p class="ui-hint">输入需与 appId 完全一致，确认按钮才会启用。</p>
      </div>
    </ConfirmDialog>

    <AppFormDialog
      :open="formOpen"
      :mode="formMode"
      :app="formApp"
      @close="closeForm"
      @created="handleCreated"
      @saved="handleSaved"
    />

    <AppDetailDialog
      :open="detailOpen"
      :app-id="detailAppId"
      @close="closeDetail"
      @edit="editFromDetail"
    />

    <SecretDialog
      :open="secretOpen"
      :result="secretResult"
      :mode="secretMode"
      @close="closeSecret"
    />
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
}

.page__head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: var(--space-md);
}

.page__title {
  font-size: var(--text-2xl);
}

.page__desc {
  margin-top: var(--space-xs);
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
}

.page__updated {
  margin-left: var(--space-sm);
  font-family: var(--font-mono);
  font-size: var(--text-xs);
}

.page__head-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-md);
}

.page__counts {
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
}

.table-skeleton {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
}

.apps-table {
  table-layout: fixed;
  width: 100%;
  min-width: 0;
}

/* 列宽按比例分配，桌面端始终撑满卡片，不产生横向滚动条 */
.apps-col--name { width: 10%; }
.apps-col--appid { width: 10%; }
.apps-col--owner { width: 11%; }
.apps-col--source { width: 8%; }
.apps-col--plan { width: 6%; }
.apps-col--status { width: 7%; }
.apps-col--types { width: 14%; }
.apps-col--quota { width: 11%; }
.apps-col--secret { width: 9%; }
.apps-col--actions { width: 14%; }

.apps-table th,
.apps-table td {
  overflow-wrap: anywhere;
}

.app-name-cell {
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.owner-cell {
  font-size: var(--text-xs);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.owner-cell__muted {
  color: var(--color-muted-foreground);
}

.plan-cell {
  white-space: nowrap;
  font-size: var(--text-xs);
}

.types-cell {
  min-width: 0;
}

.types-cell__default {
  display: block;
  margin-top: 3px;
  color: var(--color-muted-foreground);
  font-size: 11px;
  white-space: nowrap;
}

.secret-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  align-items: flex-start;
}

.secret-cell__meta {
  color: var(--color-muted-foreground);
  font-size: 11px;
  white-space: nowrap;
}

.apps-table .ui-table__actions {
  flex-wrap: wrap;
  justify-content: flex-start;
  gap: 2px;
}

.app-row-icon {
  min-width: 32px;
  padding: 6px;
  color: var(--color-muted-foreground);
}

.app-row-icon:hover:not(:disabled) {
  color: var(--color-foreground);
}

.app-row-icon--danger {
  color: var(--color-destructive);
}

.app-row-icon--danger:hover:not(:disabled) {
  color: var(--color-destructive);
  background: var(--status-down-bg);
}

.delete-app {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
  font-size: var(--text-sm);
}

.delete-app__warning {
  color: var(--status-down);
  font-size: var(--text-xs);
  line-height: 1.6;
  padding: var(--space-sm) var(--space-md);
  border: 1px solid var(--status-down-border);
  background: var(--status-down-bg);
  border-radius: var(--radius-md);
}

.apps-table__appid {
  font-weight: 500;
  text-align: left;
  color: var(--color-foreground);
}

.apps-table tbody th.apps-table__appid {
  background: transparent;
  border-bottom: 1px solid var(--color-border);
  font-size: var(--text-sm);
  font-weight: 500;
  letter-spacing: 0;
  text-transform: none;
}

.apps-table__actions-head {
  text-align: right;
}

.apps-table__row--disabled td,
.apps-table__row--disabled th {
  color: var(--color-muted-foreground);
}

.type-chips {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 4px;
  max-width: 240px;
}

.type-chip {
  display: inline-flex;
  align-items: center;
  padding: 1px 8px;
  border-radius: var(--radius-pill);
  border: 1px solid var(--color-border);
  background: var(--color-muted-solid);
  font-size: var(--text-xs);
  color: var(--color-foreground);
  white-space: nowrap;
}

.quota-cell {
  font-size: var(--text-xs);
  color: var(--color-muted-foreground);
  white-space: nowrap;
}

.quota-cell > span {
  display: block;
  line-height: 1.6;
}

.quota-cell .mono {
  color: var(--color-foreground);
}

.table-hint {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  margin-top: var(--space-md);
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.table-hint svg {
  flex: none;
  margin-top: 2px;
}

.rotate-notice {
  border: 1px solid var(--status-warn-border);
  background: var(--status-warn-bg);
  border-radius: var(--radius-md);
  padding: var(--space-sm) var(--space-md);
  font-size: var(--text-sm);
}

.rotate-notice__title {
  color: var(--status-warn);
  font-weight: 600;
}

.rotate-notice__list {
  margin: var(--space-xs) 0 0;
  padding-left: 1.2em;
  display: flex;
  flex-direction: column;
  gap: 4px;
  color: var(--color-foreground);
}

.rotate-notice__list code {
  font-family: var(--font-mono);
  font-size: 0.92em;
}

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 1099.98px) {
  /* 窄屏保留横向滚动，避免 10 列被压得不可读 */
  .apps-table {
    min-width: 1080px;
    table-layout: auto;
  }
}

@media (max-width: 720px) {
  .page__head {
    align-items: flex-start;
  }
}
</style>
