<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import {
  AppWindow,
  Loader2,
  Package,
  Pencil,
  Play,
  Plus,
  RefreshCw,
  Square,
  Trash2,
  Users,
} from 'lucide-vue-next'
import ConfirmDialog from '@/components/ui/ConfirmDialog.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import ErrorState from '@/components/ui/ErrorState.vue'
import SkeletonBlock from '@/components/ui/SkeletonBlock.vue'
import TablePagination from '@/components/ui/TablePagination.vue'
import PlanFormDialog from '@/components/plan/PlanFormDialog.vue'
import { adminApi } from '@/api/admin'
import { toErrorDisplay } from '@/api/errors'
import {
  BUILTIN_TRIAL_PLAN_CODE,
  captchaTypeLabel,
  type Plan,
  type PlanUpdateResult,
} from '@/api/types'
import { pushToast } from '@/stores/toast'
import { formatNumber, formatTime } from '@/utils/format'

type PlanActionKind = 'enable' | 'disable' | 'delete'

interface PendingAction {
  kind: PlanActionKind
  plan: Plan
}

const plans = ref<Plan[]>([])
const loading = ref(false)
const lastLoadedAt = ref<number | null>(null)
const errorTitle = ref('')
const errorMessage = ref('')
const errorHint = ref('')
const errorRetryable = ref(false)

const formOpen = ref(false)
const formMode = ref<'create' | 'edit'>('create')
const formPlan = ref<Plan | null>(null)

const pendingAction = ref<PendingAction | null>(null)
const actionLoading = ref(false)

let loadSequence = 0

const sortedPlans = computed(() =>
  [...plans.value].sort(
    (left, right) => left.sortOrder - right.sortOrder || left.code.localeCompare(right.code),
  ),
)
const hasPlans = computed(() => plans.value.length > 0)

/* ---- 套餐卡片分页（客户端） ---- */
const page = ref(1)
const pageSize = ref(6)
const pagedPlans = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return sortedPlans.value.slice(start, start + pageSize.value)
})
watch(
  () => sortedPlans.value.length,
  () => {
    const maxPage = Math.max(1, Math.ceil(sortedPlans.value.length / pageSize.value))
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
const listUnavailable = computed(() => Boolean(errorTitle.value) && !hasPlans.value)
const lastLoadedText = computed(() =>
  lastLoadedAt.value ? formatTime(lastLoadedAt.value) : '尚未同步',
)
const enabledCount = computed(() => plans.value.filter((plan) => plan.enabled).length)
const totalUsers = computed(() => plans.value.reduce((sum, plan) => sum + plan.userCount, 0))
const totalApps = computed(() => plans.value.reduce((sum, plan) => sum + plan.appCount, 0))

const confirmConfig = computed(() => {
  const pending = pendingAction.value
  if (!pending) {
    return {
      title: '',
      description: '',
      confirmLabel: '确认',
      danger: false,
    }
  }
  if (pending.kind === 'delete') {
    return {
      title: '删除套餐',
      description: '删除后不可恢复；套餐编码可重新创建。',
      confirmLabel: '确认删除',
      danger: true,
    }
  }
  return {
    title: '停用套餐',
    description: '停用后客户将无法新购 / 使用该套餐；已创建应用的运行不受影响。',
    confirmLabel: '确认停用',
    danger: true,
  }
})

const confirmBody = computed(() => {
  const pending = pendingAction.value
  if (!pending) return ''
  if (pending.kind === 'delete') {
    return `确认删除套餐「${pending.plan.name}」（${pending.plan.code}）？`
  }
  return `确认停用套餐「${pending.plan.name}」（${pending.plan.code}）？`
})

function clearError(): void {
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''
  errorRetryable.value = false
}

async function loadPlans(options: { silent?: boolean } = {}): Promise<void> {
  const sequence = (loadSequence += 1)
  loading.value = true
  if (!options.silent) clearError()
  try {
    const list = await adminApi.listPlans()
    if (sequence !== loadSequence) return
    plans.value = list
    lastLoadedAt.value = Date.now()
    clearError()
  } catch (cause) {
    if (sequence !== loadSequence) return
    const display = toErrorDisplay(cause)
    if (!options.silent) {
      errorTitle.value = display.title
      errorMessage.value = display.message
      errorHint.value = display.hint ?? ''
      errorRetryable.value = display.retryable
    } else {
      pushToast({ kind: 'error', title: display.title, message: display.message })
    }
  } finally {
    if (sequence === loadSequence) loading.value = false
  }
}

function openCreate(): void {
  formMode.value = 'create'
  formPlan.value = null
  formOpen.value = true
}

function openEdit(plan: Plan): void {
  formMode.value = 'edit'
  formPlan.value = plan
  formOpen.value = true
}

function closeForm(): void {
  formOpen.value = false
  formPlan.value = null
}

async function handleSaved(result: PlanUpdateResult): Promise<void> {
  const mode = formMode.value
  closeForm()
  if (mode === 'create') {
    pushToast({
      kind: 'success',
      title: '套餐已创建',
      message: `套餐「${result.plan.name}」（${result.plan.code}）已保存，可在客户门户使用。`,
    })
  } else if (result.syncedApps > 0) {
    pushToast({
      kind: 'success',
      title: '套餐已保存',
      message: `配置已更新，并同步 ${result.syncedApps} 个应用。`,
    })
  } else {
    pushToast({
      kind: 'success',
      title: '套餐已保存',
      message: '配置已更新；当前没有需要同步的应用。',
    })
  }
  await loadPlans({ silent: true })
}

function isTrialPlan(plan: Plan): boolean {
  return plan.code === BUILTIN_TRIAL_PLAN_CODE
}

/** 删除前置限制：内置套餐 / 仍被用户或应用引用时禁用按钮 */
function deleteBlockedReason(plan: Plan): string {
  if (plan.builtin) return '内置套餐不允许删除'
  if (plan.userCount > 0) return `仍有 ${plan.userCount} 个用户使用该套餐，无法删除`
  if (plan.appCount > 0) return `仍有 ${plan.appCount} 个应用使用该套餐，无法删除`
  return ''
}

function disableBlockedReason(plan: Plan): string {
  if (isTrialPlan(plan)) return '内置体验版（TRIAL）不允许停用'
  return ''
}

async function togglePlan(plan: Plan): Promise<void> {
  if (actionLoading.value) return
  if (!plan.enabled) {
    actionLoading.value = true
    try {
      await adminApi.enablePlan(plan.code)
      pushToast({
        kind: 'success',
        title: '套餐已启用',
        message: `套餐「${plan.name}」（${plan.code}）已恢复使用。`,
      })
      await loadPlans({ silent: true })
    } catch (cause) {
      const display = toErrorDisplay(cause)
      pushToast({ kind: 'error', title: display.title, message: display.message })
    } finally {
      actionLoading.value = false
    }
    return
  }
  if (disableBlockedReason(plan)) return
  pendingAction.value = { kind: 'disable', plan }
}

function requestDelete(plan: Plan): void {
  if (deleteBlockedReason(plan) || actionLoading.value) return
  pendingAction.value = { kind: 'delete', plan }
}

function cancelAction(): void {
  if (actionLoading.value) return
  pendingAction.value = null
}

async function runAction(): Promise<void> {
  const pending = pendingAction.value
  if (!pending || actionLoading.value) return
  actionLoading.value = true
  try {
    if (pending.kind === 'delete') {
      await adminApi.deletePlan(pending.plan.code)
      pushToast({
        kind: 'success',
        title: '套餐已删除',
        message: `套餐「${pending.plan.name}」（${pending.plan.code}）已删除。`,
      })
    } else {
      await adminApi.disablePlan(pending.plan.code)
      pushToast({
        kind: 'success',
        title: '套餐已停用',
        message: `套餐「${pending.plan.name}」（${pending.plan.code}）已停用，已创建应用继续运行。`,
      })
    }
    pendingAction.value = null
    await loadPlans({ silent: true })
  } catch (cause) {
    pendingAction.value = null
    const display = toErrorDisplay(cause)
    pushToast({ kind: 'error', title: display.title, message: display.message })
  } finally {
    actionLoading.value = false
  }
}

onMounted(() => {
  void loadPlans()
})
</script>

<template>
  <div class="page">
    <div class="page__head">
      <div>
        <h2 class="page__title">套餐管理</h2>
        <p class="page__desc">
          管理客户门户的套餐：应用上限、允许类型、三项配额与 Ticket TTL；保存后会把该套餐下用户的自助应用同步为新配置。
          <span class="page__updated">最近同步 {{ lastLoadedText }}</span>
        </p>
      </div>
      <div class="page__head-actions">
        <span class="page__counts">
          共 {{ formatNumber(plans.length) }} 个 · 启用 {{ formatNumber(enabledCount) }} · 用户
          {{ formatNumber(totalUsers) }} · 应用 {{ formatNumber(totalApps) }}
        </span>
        <button type="button" class="ui-btn ui-btn--outline ui-btn--sm" :disabled="loading" @click="loadPlans()">
          <RefreshCw :size="15" :class="{ spin: loading }" aria-hidden="true" />
          {{ loading ? '刷新中…' : '刷新列表' }}
        </button>
        <button type="button" class="ui-btn ui-btn--primary ui-btn--sm" @click="openCreate">
          <Plus :size="15" aria-hidden="true" />
          新增套餐
        </button>
      </div>
    </div>

    <ErrorState
      v-if="errorTitle && !listUnavailable && hasPlans"
      :title="errorTitle"
      :message="errorMessage"
      :hint="errorHint"
      :retryable="errorRetryable"
      :retrying="loading"
      @retry="loadPlans()"
    />

    <section class="ui-card plans-panel" aria-labelledby="plans-panel-title">
      <div class="ui-card__header">
        <div>
          <h3 id="plans-panel-title" class="ui-card__title">套餐列表</h3>
          <p class="ui-card__desc">
            内置套餐允许改配置但不允许删除；TRIAL 为内置体验版，不允许停用。
          </p>
        </div>
      </div>

      <div class="ui-card__body">
        <div v-if="loading && !hasPlans" class="plans-skeleton" aria-busy="true" aria-label="套餐列表加载中">
          <SkeletonBlock v-for="index in 3" :key="index" height="220px" radius="var(--radius-md)" />
        </div>

        <ErrorState
          v-else-if="listUnavailable"
          :title="errorTitle"
          :message="errorMessage"
          :hint="errorHint"
          :retryable="errorRetryable"
          :retrying="loading"
          @retry="loadPlans()"
        />

        <EmptyState
          v-else-if="!hasPlans"
          title="暂无套餐"
          description="创建第一个套餐后，客户在门户注册 / 升级时即可选择。建议先保留内置体验版（TRIAL）。"
        >
          <button type="button" class="ui-btn ui-btn--outline ui-btn--sm" @click="openCreate">
            <Plus :size="14" aria-hidden="true" />
            新增套餐
          </button>
        </EmptyState>

        <div v-else class="plans-grid" :aria-busy="loading">
          <article
            v-for="plan in pagedPlans"
            :key="plan.code"
            class="plan-card"
            :class="{ 'plan-card--disabled': !plan.enabled }"
          >
            <header class="plan-card__head">
              <span class="plan-card__icon" aria-hidden="true">
                <Package :size="18" />
              </span>
              <div class="plan-card__heading">
                <div class="plan-card__title-row">
                  <h4 class="plan-card__name">{{ plan.name }}</h4>
                  <span v-if="plan.builtin" class="ui-badge">内置</span>
                  <span class="ui-badge" :class="plan.enabled ? 'ui-badge--up' : 'ui-badge--down'">
                    <span class="ui-dot" aria-hidden="true" />
                    {{ plan.enabled ? '启用' : '停用' }}
                  </span>
                </div>
                <p class="plan-card__code mono">{{ plan.code }} · 排序 {{ plan.sortOrder }}</p>
              </div>
            </header>

            <p class="plan-card__desc">{{ plan.description || '暂无描述' }}</p>

            <dl class="plan-card__stats">
              <div>
                <dt><Users :size="13" aria-hidden="true" /> 用户</dt>
                <dd class="mono">{{ formatNumber(plan.userCount) }}</dd>
              </div>
              <div>
                <dt><AppWindow :size="13" aria-hidden="true" /> 应用</dt>
                <dd class="mono">{{ formatNumber(plan.appCount) }}</dd>
              </div>
              <div>
                <dt>应用上限</dt>
                <dd class="mono">{{ formatNumber(plan.maxApps) }}</dd>
              </div>
            </dl>

            <div class="plan-card__types">
              <span v-for="type in plan.allowedTypes" :key="type" class="type-chip" :title="type">
                {{ captchaTypeLabel(type) }}
              </span>
            </div>

            <dl class="plan-card__quotas">
              <div>
                <dt>挑战 / 分钟</dt>
                <dd class="mono">{{ formatNumber(plan.quotas.challengePerMinute) }}</dd>
              </div>
              <div>
                <dt>校验 / 分钟</dt>
                <dd class="mono">{{ formatNumber(plan.quotas.verifyPerMinute) }}</dd>
              </div>
              <div>
                <dt>挑战 / 天</dt>
                <dd class="mono">{{ formatNumber(plan.quotas.challengePerDay) }}</dd>
              </div>
              <div>
                <dt>Ticket TTL</dt>
                <dd class="mono">{{ plan.ticketTtlSeconds }} 秒</dd>
              </div>
            </dl>

            <footer class="plan-card__actions">
              <button
                type="button"
                class="ui-btn ui-btn--outline ui-btn--sm"
                :aria-label="`编辑套餐 ${plan.name}`"
                @click="openEdit(plan)"
              >
                <Pencil :size="14" aria-hidden="true" />
                编辑
              </button>
              <button
                v-if="plan.enabled"
                type="button"
                class="ui-btn ui-btn--ghost ui-btn--sm plan-card__danger"
                :disabled="Boolean(disableBlockedReason(plan)) || actionLoading"
                :title="disableBlockedReason(plan) || `停用套餐 ${plan.name}`"
                :aria-label="`停用套餐 ${plan.name}`"
                @click="togglePlan(plan)"
              >
                <Square :size="14" aria-hidden="true" />
                停用
              </button>
              <button
                v-else
                type="button"
                class="ui-btn ui-btn--outline ui-btn--sm"
                :disabled="actionLoading"
                :aria-label="`启用套餐 ${plan.name}`"
                @click="togglePlan(plan)"
              >
                <Loader2 v-if="actionLoading" :size="14" class="spin" aria-hidden="true" />
                <Play v-else :size="14" aria-hidden="true" />
                启用
              </button>
              <button
                type="button"
                class="ui-btn ui-btn--ghost ui-btn--sm plan-card__danger plan-card__delete"
                :disabled="Boolean(deleteBlockedReason(plan)) || actionLoading"
                :title="deleteBlockedReason(plan) || `删除套餐 ${plan.name}`"
                :aria-label="`删除套餐 ${plan.name}`"
                @click="requestDelete(plan)"
              >
                <Trash2 :size="14" aria-hidden="true" />
                删除
              </button>
            </footer>
          </article>
        </div>

        <TablePagination
          v-if="hasPlans"
          :page="page"
          :size="pageSize"
          :total="sortedPlans.length"
          :size-options="[6, 12, 24]"
          :disabled="loading"
          @update:page="changePage"
          @update:size="changePageSize"
        />

        <p class="table-hint">
          <Package :size="14" aria-hidden="true" />
          删除套餐要求没有用户与应用引用；保存套餐时服务端返回 syncedApps，提示本次同步了多少个应用。
        </p>
      </div>
    </section>

    <PlanFormDialog
      :open="formOpen"
      :mode="formMode"
      :plan="formPlan"
      @close="closeForm"
      @saved="handleSaved"
    />

    <ConfirmDialog
      :open="Boolean(pendingAction)"
      :title="confirmConfig.title"
      :description="confirmConfig.description"
      :confirm-label="confirmConfig.confirmLabel"
      :danger="confirmConfig.danger"
      :loading="actionLoading"
      @cancel="cancelAction"
      @confirm="runAction"
    >
      <p>{{ confirmBody }}</p>
      <p v-if="pendingAction?.kind === 'delete'" class="confirm-note">
        删除后该套餐编码可重新创建；请确认没有用户或应用仍在使用。
      </p>
      <p v-else class="confirm-note">
        停用后不影响已创建应用的运行，但客户门户将不再展示 / 允许选择该套餐。
      </p>
    </ConfirmDialog>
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
  gap: var(--space-sm);
}

.page__counts {
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
  margin-right: var(--space-xs);
}

.plans-panel {
  overflow: hidden;
}

.plans-skeleton {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: var(--space-md);
}

.plans-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: var(--space-md);
}

.plan-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
  padding: var(--space-md);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-card-solid);
  box-shadow: var(--shadow-sm);
}

.plan-card--disabled {
  background: var(--color-muted);
}

.plan-card--disabled .plan-card__name {
  color: var(--color-muted-foreground);
}

.plan-card__head {
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
}

.plan-card__icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  flex: none;
  border-radius: var(--radius-sm);
  border: 1px solid var(--status-up-border);
  background: var(--status-up-bg);
  color: var(--status-up);
}

.plan-card__heading {
  flex: 1;
  min-width: 0;
}

.plan-card__title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-xs);
}

.plan-card__name {
  font-size: var(--text-lg);
  font-family: var(--font-display);
  font-weight: 600;
  margin-right: var(--space-xs);
}

.plan-card__code {
  margin-top: 2px;
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.plan-card__desc {
  min-height: 2.8em;
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
  line-height: 1.6;
}

.plan-card__stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-sm);
  margin: 0;
  padding: var(--space-sm) var(--space-md);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-muted);
}

.plan-card__stats dt {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--color-muted-foreground);
  font-size: 11px;
}

.plan-card__stats dd {
  margin: 2px 0 0;
  font-size: var(--text-base);
  font-weight: 600;
}

.plan-card__types {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.type-chip {
  display: inline-flex;
  align-items: center;
  padding: 1px 8px;
  border-radius: var(--radius-pill);
  border: 1px solid var(--color-border);
  background: var(--color-muted-solid);
  font-size: var(--text-xs);
  white-space: nowrap;
}

.plan-card__quotas {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-xs) var(--space-md);
  margin: 0;
}

.plan-card__quotas>div {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--space-sm);
  padding-bottom: 4px;
  border-bottom: 1px dashed var(--color-border);
}

.plan-card__quotas dt {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.plan-card__quotas dd {
  margin: 0;
  font-size: var(--text-xs);
}

.plan-card__actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-xs);
  margin-top: auto;
  padding-top: var(--space-sm);
  border-top: 1px solid var(--color-border);
}

.plan-card__delete {
  margin-left: auto;
}

.plan-card__danger {
  color: var(--color-destructive);
}

.plan-card__danger:hover:not(:disabled) {
  color: var(--color-destructive);
  background: var(--status-down-bg);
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

.confirm-note {
  margin-top: var(--space-sm);
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 720px) {
  .page__head {
    align-items: flex-start;
  }

  .plans-grid,
  .plans-skeleton {
    grid-template-columns: minmax(0, 1fr);
  }

  .plan-card__quotas {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
