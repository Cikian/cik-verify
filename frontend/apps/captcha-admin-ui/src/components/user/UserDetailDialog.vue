<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Loader2, RefreshCw, ShieldCheck, TriangleAlert, UserRoundCog, Users } from 'lucide-vue-next'
import BaseModal from '@/components/ui/BaseModal.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import ErrorState from '@/components/ui/ErrorState.vue'
import SkeletonBlock from '@/components/ui/SkeletonBlock.vue'
import { adminApi } from '@/api/admin'
import { toErrorDisplay } from '@/api/errors'
import {
  userStatusLabel,
  type AdminUser,
  type Plan,
  type UserAppItem,
  type UserDetailResult,
} from '@/api/types'
import { pushToast } from '@/stores/toast'
import { EMPTY_PLACEHOLDER, formatDateTime, formatNumber } from '@/utils/format'

const props = defineProps<{
  open: boolean
  userId: number | null
  /** 套餐列表由列表页统一加载，避免详情弹窗重复请求 */
  plans: Plan[]
}>()

const emit = defineEmits<{ close: []; updated: [user: AdminUser] }>()

const user = ref<AdminUser | null>(null)
const apps = ref<UserAppItem[]>([])
const loading = ref(false)
const errorTitle = ref('')
const errorMessage = ref('')
const errorHint = ref('')
const errorRetryable = ref(false)

const toggleConfirmOpen = ref(false)
const toggleLoading = ref(false)
const planDraft = ref('')
const planConfirmOpen = ref(false)
const planSaving = ref(false)
const planError = ref('')

let loadSequence = 0

const busy = computed(() => toggleLoading.value || planSaving.value)
const isActive = computed(() => user.value?.status === 'ACTIVE')
const disableBlocked = computed(() => false)
const currentPlan = computed(() =>
  props.plans.find((plan) => plan.code === user.value?.planCode) ?? null,
)
const planOptions = computed(() =>
  props.plans
    .filter((plan) => plan.enabled || plan.code === user.value?.planCode || plan.code === currentPlan.value?.code)
    .slice()
    .sort((left, right) => left.sortOrder - right.sortOrder || left.code.localeCompare(right.code)),
)
const canSwitchPlan = computed(
  () => Boolean(user.value) && planOptions.value.length > 0 && planDraft.value !== user.value?.planCode,
)
const planTarget = computed(() => props.plans.find((plan) => plan.code === planDraft.value) ?? null)
const planAppsHint = computed(() => {
  const count = user.value?.appCount ?? 0
  return count > 0
    ? `切换后会把该用户 ${count} 个自助应用的配额与允许类型同步为新套餐配置。`
    : '该用户当前没有自助创建的应用，切换套餐不会同步应用配置。'
})

function clearError(): void {
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''
  errorRetryable.value = false
}

function resetActions(): void {
  toggleConfirmOpen.value = false
  toggleLoading.value = false
  planConfirmOpen.value = false
  planSaving.value = false
  planError.value = ''
}

async function load(): Promise<void> {
  if (!props.userId) return
  const sequence = (loadSequence += 1)
  loading.value = true
  clearError()
  resetActions()
  try {
    const result: UserDetailResult = await adminApi.getUser(props.userId)
    if (sequence !== loadSequence) return
    user.value = result.user
    apps.value = result.apps
    planDraft.value = result.user.planCode
  } catch (cause) {
    if (sequence !== loadSequence) return
    user.value = null
    apps.value = []
    const display = toErrorDisplay(cause)
    errorTitle.value = display.title
    errorMessage.value = display.message
    errorHint.value = display.hint ?? ''
    errorRetryable.value = display.retryable
  } finally {
    if (sequence === loadSequence) loading.value = false
  }
}

watch(
  () => [props.open, props.userId] as const,
  ([open]) => {
    if (open) {
      user.value = null
      apps.value = []
      void load()
    } else {
      loadSequence += 1
      user.value = null
      apps.value = []
      clearError()
      resetActions()
      loading.value = false
    }
  },
  { immediate: true },
)

function requestToggle(): void {
  if (!user.value || busy.value) return
  planConfirmOpen.value = false
  toggleConfirmOpen.value = true
}

function cancelToggle(): void {
  if (toggleLoading.value) return
  toggleConfirmOpen.value = false
}

async function confirmToggle(): Promise<void> {
  const target = user.value
  if (!target || toggleLoading.value) return
  toggleLoading.value = true
  try {
    const updated = isActive.value
      ? await adminApi.disableUser(target.id)
      : await adminApi.enableUser(target.id)
    user.value = updated
    toggleConfirmOpen.value = false
    emit('updated', updated)
    pushToast({
      kind: 'success',
      title: updated.status === 'ACTIVE' ? '用户已启用' : '用户已禁用',
      message:
        updated.status === 'ACTIVE'
          ? `${updated.email} 现在可以登录客户门户。`
          : `${updated.email} 已无法登录客户门户；其已有应用的接入不受影响，如需停止请到应用页单独停用。`,
    })
  } catch (cause) {
    const display = toErrorDisplay(cause)
    pushToast({ kind: 'error', title: display.title, message: display.message })
  } finally {
    toggleLoading.value = false
  }
}

function requestPlanSwitch(): void {
  if (!canSwitchPlan.value || busy.value) return
  planError.value = ''
  toggleConfirmOpen.value = false
  planConfirmOpen.value = true
}

function cancelPlanSwitch(): void {
  if (planSaving.value) return
  planConfirmOpen.value = false
}

async function confirmPlanSwitch(): Promise<void> {
  const target = user.value
  const plan = planTarget.value
  if (!target || !plan || planSaving.value) return
  planSaving.value = true
  try {
    const result = await adminApi.updateUserPlan(target.id, plan.code)
    user.value = result.user
    planDraft.value = result.user.planCode
    planConfirmOpen.value = false
    emit('updated', result.user)
    pushToast({
      kind: 'success',
      title: '套餐已切换',
      message:
        result.syncedApps > 0
          ? `${result.user.email} 的套餐已切换为「${plan.name}」，并同步 ${result.syncedApps} 个应用。`
          : `${result.user.email} 的套餐已切换为「${plan.name}」，没有需要同步的应用。`,
    })
    // 应用列表中的 planCode 可能已更新，重新拉取详情
    void load()
  } catch (cause) {
    const display = toErrorDisplay(cause)
    planError.value = `${display.title}：${display.message}`
    pushToast({ kind: 'error', title: display.title, message: display.message })
  } finally {
    planSaving.value = false
  }
}

function close(): void {
  if (busy.value) return
  emit('close')
}
</script>

<template>
  <BaseModal
    :open="open"
    :title="user ? `用户详情 · ${user.email}` : '用户详情'"
    description="数据来自 GET /admin/v1/users/{id}；禁用用户只影响门户登录，不影响其已有应用的接入。"
    size="lg"
    :closable="!busy"
    @close="close"
  >
    <div class="user-detail">
      <div v-if="loading && !user" class="user-detail__loading" aria-busy="true" aria-label="用户详情加载中">
        <SkeletonBlock width="45%" height="18px" />
        <SkeletonBlock width="65%" height="14px" />
        <SkeletonBlock width="90%" height="14px" />
        <SkeletonBlock width="80%" height="14px" />
        <SkeletonBlock width="100%" height="120px" />
      </div>

      <ErrorState
        v-else-if="errorTitle"
        :title="errorTitle"
        :message="errorMessage"
        :hint="errorHint"
        :retryable="errorRetryable"
        :retrying="loading"
        @retry="load"
      />

      <template v-else-if="user">
        <header class="user-head">
          <span class="user-head__avatar" aria-hidden="true">
            <Users :size="22" />
          </span>
          <div class="user-head__main">
            <p class="user-head__email mono">{{ user.email }}</p>
            <p class="user-head__nickname">
              {{ user.nickname || '未设置昵称' }} · ID {{ user.id }}
            </p>
          </div>
          <div class="user-head__badges">
            <span class="ui-badge" :class="user.status === 'ACTIVE' ? 'ui-badge--up' : 'ui-badge--down'">
              <span class="ui-dot" aria-hidden="true" />
              {{ userStatusLabel(user.status) }}
            </span>
            <span class="ui-badge">{{ user.planName || user.planCode }}</span>
            <span v-if="!user.emailVerified" class="ui-badge ui-badge--warn">邮箱未验证</span>
          </div>
        </header>

        <dl class="user-grid">
          <div>
            <dt>邮箱</dt>
            <dd class="mono">{{ user.email }}</dd>
          </div>
          <div>
            <dt>昵称</dt>
            <dd>{{ user.nickname || EMPTY_PLACEHOLDER }}</dd>
          </div>
          <div>
            <dt>套餐</dt>
            <dd>
              {{ user.planName || EMPTY_PLACEHOLDER }}
              <span class="mono user-grid__sub">{{ user.planCode }}</span>
            </dd>
          </div>
          <div>
            <dt>应用数</dt>
            <dd class="mono">{{ formatNumber(user.appCount) }}</dd>
          </div>
          <div>
            <dt>注册时间</dt>
            <dd class="mono">{{ formatDateTime(user.createdAt) }}</dd>
          </div>
          <div>
            <dt>最近登录</dt>
            <dd class="mono">{{ user.lastLoginAt ? formatDateTime(user.lastLoginAt) : '从未登录' }}</dd>
          </div>
        </dl>

        <section class="user-actions" aria-labelledby="user-actions-title">
          <h3 id="user-actions-title" class="user-actions__title">
            <UserRoundCog :size="16" aria-hidden="true" />
            账号操作
          </h3>

          <div class="action-row">
            <div class="action-row__text">
              <p class="action-row__label">账号状态</p>
              <p class="action-row__hint">
                {{
                  isActive
                    ? '禁用后该用户无法登录门户，已有应用仍可正常接入；如需停止应用请到应用页单独停用。'
                    : '当前账号已禁用，启用后用户可以重新登录门户。'
                }}
              </p>
            </div>
            <button
              type="button"
              class="ui-btn ui-btn--outline"
              :class="{ 'action-danger': isActive }"
              :disabled="busy || disableBlocked"
              @click="requestToggle"
            >
              <ShieldCheck :size="15" aria-hidden="true" />
              {{ isActive ? '禁用用户' : '启用用户' }}
            </button>
          </div>

          <div v-if="toggleConfirmOpen" class="inline-confirm" role="alert">
            <TriangleAlert :size="16" class="inline-confirm__icon" aria-hidden="true" />
            <div class="inline-confirm__body">
              <p class="inline-confirm__title">
                确认{{ isActive ? '禁用' : '启用' }}用户 <span class="mono">{{ user.email }}</span>？
              </p>
              <p class="inline-confirm__hint">
                {{
                  isActive
                    ? '禁用后该用户无法登录客户门户，但其已有应用的接入不受影响。'
                    : '启用后该用户可以重新登录客户门户。'
                }}
              </p>
              <div class="inline-confirm__actions">
                <button type="button" class="ui-btn ui-btn--outline ui-btn--sm" :disabled="toggleLoading" @click="cancelToggle">
                  取消
                </button>
                <button
                  type="button"
                  class="ui-btn ui-btn--sm"
                  :class="isActive ? 'ui-btn--danger' : 'ui-btn--primary'"
                  :disabled="toggleLoading"
                  @click="confirmToggle"
                >
                  <Loader2 v-if="toggleLoading" :size="14" class="spin" aria-hidden="true" />
                  {{ toggleLoading ? '处理中…' : isActive ? '确认禁用' : '确认启用' }}
                </button>
              </div>
            </div>
          </div>

          <div class="action-row action-row--stack">
            <div class="action-row__text">
              <p class="action-row__label">切换套餐</p>
              <p class="action-row__hint">
                切换用户套餐后，会把该用户自助创建的应用配额 / 类型同步为新套餐配置。
              </p>
            </div>
            <div class="plan-switch">
              <label class="sr-only" for="user-plan-select">目标套餐</label>
              <select
                id="user-plan-select"
                v-model="planDraft"
                class="ui-select plan-switch__select"
                :disabled="busy || planOptions.length === 0"
                @change="planConfirmOpen = false; planError = ''"
              >
                <option v-if="planOptions.length === 0" :value="user.planCode">
                  套餐列表不可用
                </option>
                <option v-for="plan in planOptions" :key="plan.code" :value="plan.code">
                  {{ plan.name }}（{{ plan.code }}）{{ plan.enabled ? '' : ' · 已停用' }}
                </option>
              </select>
              <button
                type="button"
                class="ui-btn ui-btn--primary"
                :disabled="!canSwitchPlan || busy"
                @click="requestPlanSwitch"
              >
                <UserRoundCog :size="15" aria-hidden="true" />
                切换套餐
              </button>
            </div>
            <p v-if="planOptions.length === 0" class="ui-hint">套餐列表未加载成功，暂时无法切换套餐；可关闭后重试。</p>
          </div>

          <div v-if="planConfirmOpen" class="inline-confirm inline-confirm--warn" role="alert">
            <TriangleAlert :size="16" class="inline-confirm__icon" aria-hidden="true" />
            <div class="inline-confirm__body">
              <p class="inline-confirm__title">
                确认把 <span class="mono">{{ user.email }}</span> 的套餐从
                <strong>{{ user.planName || user.planCode }}</strong> 切换为
                <strong>{{ planTarget?.name || planDraft }}</strong>？
              </p>
              <p class="inline-confirm__hint">{{ planAppsHint }}</p>
              <p v-if="planError" class="inline-confirm__error" role="alert">{{ planError }}</p>
              <div class="inline-confirm__actions">
                <button type="button" class="ui-btn ui-btn--outline ui-btn--sm" :disabled="planSaving" @click="cancelPlanSwitch">
                  取消
                </button>
                <button type="button" class="ui-btn ui-btn--primary ui-btn--sm" :disabled="planSaving" @click="confirmPlanSwitch">
                  <Loader2 v-if="planSaving" :size="14" class="spin" aria-hidden="true" />
                  {{ planSaving ? '切换中…' : '确认切换' }}
                </button>
              </div>
            </div>
          </div>
        </section>

        <section class="user-apps" aria-labelledby="user-apps-title">
          <div class="user-apps__head">
            <h3 id="user-apps-title" class="user-apps__title">该用户的应用</h3>
            <span class="user-apps__count mono">{{ apps.length }} 个</span>
          </div>

          <EmptyState
            v-if="apps.length === 0"
            compact
            title="该用户还没有应用"
            description="用户可在客户门户自助创建应用；创建后套餐的配额与类型会自动应用。"
          />

          <div v-else class="ui-table-wrap">
            <table class="ui-table user-apps__table">
              <caption class="sr-only">该用户的应用列表</caption>
              <thead>
                <tr>
                  <th scope="col">应用 ID</th>
                  <th scope="col">名称</th>
                  <th scope="col">状态</th>
                  <th scope="col">套餐</th>
                  <th scope="col">创建时间</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="app in apps" :key="app.appId" :class="{ 'user-apps__row--disabled': !app.enabled }">
                  <th scope="row" class="mono user-apps__appid">{{ app.appId }}</th>
                  <td>{{ app.name || EMPTY_PLACEHOLDER }}</td>
                  <td>
                    <span class="ui-badge" :class="app.enabled ? 'ui-badge--up' : 'ui-badge--down'">
                      <span class="ui-dot" aria-hidden="true" />
                      {{ app.enabled ? '启用' : '停用' }}
                    </span>
                  </td>
                  <td class="mono">{{ app.planCode || EMPTY_PLACEHOLDER }}</td>
                  <td class="mono">{{ formatDateTime(app.createdAt) }}</td>
                </tr>
              </tbody>
            </table>
          </div>

          <p class="user-apps__hint">
            <ShieldCheck :size="14" aria-hidden="true" />
            应用的启停、密钥轮换与删除请到「应用」页操作；本页只做用户维度的账号与套餐管理。
          </p>
        </section>
      </template>
    </div>

    <template #footer>
      <button type="button" class="ui-btn ui-btn--ghost" :disabled="loading || busy" @click="load">
        <RefreshCw :size="14" :class="{ spin: loading }" aria-hidden="true" />
        刷新
      </button>
      <button type="button" class="ui-btn ui-btn--outline" :disabled="busy" @click="close">关闭</button>
    </template>
  </BaseModal>
</template>

<style scoped>
.user-detail {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.user-detail__loading {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
}

.user-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-md);
  padding: var(--space-md);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-muted);
}

.user-head__avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  flex: none;
  border-radius: var(--radius-md);
  border: 1px solid var(--status-up-border);
  background: var(--status-up-bg);
  color: var(--status-up);
}

.user-head__main {
  flex: 1;
  min-width: 0;
}

.user-head__email {
  font-size: var(--text-base);
  font-weight: 600;
  overflow-wrap: anywhere;
}

.user-head__nickname {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.user-head__badges {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-xs);
}

.user-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-md) var(--space-lg);
  margin: 0;
}

.user-grid > div {
  min-width: 0;
}

.user-grid dt {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  margin-bottom: 2px;
}

.user-grid dd {
  margin: 0;
  font-size: var(--text-sm);
  overflow-wrap: anywhere;
}

.user-grid__sub {
  margin-left: var(--space-xs);
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.user-actions {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
  padding: var(--space-md);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.user-actions__title {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: var(--text-sm);
  color: var(--color-muted-foreground);
  letter-spacing: 0.04em;
  text-transform: uppercase;
}

.action-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-md);
}

.action-row--stack {
  flex-direction: column;
  align-items: stretch;
}

.action-row__text {
  min-width: 0;
}

.action-row__label {
  font-size: var(--text-sm);
  font-weight: 600;
}

.action-row__hint {
  margin-top: 2px;
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  line-height: 1.6;
}

.action-danger {
  color: var(--color-destructive);
}

.action-danger:hover:not(:disabled) {
  border-color: var(--color-destructive);
  background: var(--status-down-bg);
}

.plan-switch {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-sm);
  align-items: center;
}

.plan-switch__select {
  flex: 1;
  min-width: 180px;
}

.inline-confirm {
  display: flex;
  gap: var(--space-sm);
  padding: var(--space-sm) var(--space-md);
  border: 1px solid var(--status-down-border);
  background: var(--status-down-bg);
  border-radius: var(--radius-md);
}

.inline-confirm--warn {
  border-color: var(--status-warn-border);
  background: var(--status-warn-bg);
}

.inline-confirm__icon {
  flex: none;
  margin-top: 2px;
  color: var(--color-destructive);
}

.inline-confirm--warn .inline-confirm__icon {
  color: var(--status-warn);
}

.inline-confirm__body {
  flex: 1;
  min-width: 0;
}

.inline-confirm__title {
  font-weight: 600;
  font-size: var(--text-sm);
}

.inline-confirm__hint {
  margin-top: 2px;
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  line-height: 1.6;
}

.inline-confirm__error {
  margin-top: var(--space-xs);
  color: var(--color-destructive);
  font-size: var(--text-xs);
}

.inline-confirm__actions {
  display: flex;
  justify-content: flex-end;
  gap: var(--space-sm);
  margin-top: var(--space-sm);
}

.user-apps {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
}

.user-apps__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-sm);
}

.user-apps__title {
  font-size: var(--text-sm);
  color: var(--color-muted-foreground);
  letter-spacing: 0.04em;
  text-transform: uppercase;
}

.user-apps__count {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.user-apps__table {
  min-width: 620px;
}

.user-apps__appid {
  text-align: left;
  font-weight: 500;
  color: var(--color-foreground);
  background: transparent;
  border-bottom: 1px solid var(--color-border);
  letter-spacing: 0;
  text-transform: none;
}

.user-apps__row--disabled td,
.user-apps__row--disabled th {
  color: var(--color-muted-foreground);
}

.user-apps__hint {
  display: inline-flex;
  align-items: flex-start;
  gap: 6px;
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.user-apps__hint svg {
  flex: none;
  margin-top: 2px;
}

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 640px) {
  .user-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .action-row {
    align-items: flex-start;
  }

  .plan-switch {
    flex-direction: column;
    align-items: stretch;
  }

  .inline-confirm__actions {
    justify-content: stretch;
  }

  .inline-confirm__actions .ui-btn {
    flex: 1;
  }
}
</style>
