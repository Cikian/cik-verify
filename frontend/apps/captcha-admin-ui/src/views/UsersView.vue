<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Eye, RefreshCw, RotateCcw, Search, Users } from 'lucide-vue-next'
import EmptyState from '@/components/ui/EmptyState.vue'
import ErrorState from '@/components/ui/ErrorState.vue'
import SkeletonBlock from '@/components/ui/SkeletonBlock.vue'
import TablePagination from '@/components/ui/TablePagination.vue'
import UserDetailDialog from '@/components/user/UserDetailDialog.vue'
import { adminApi } from '@/api/admin'
import { toErrorDisplay } from '@/api/errors'
import {
  userStatusLabel,
  type AdminUser,
  type AdminUserStatus,
  type Plan,
} from '@/api/types'
import { pushToast } from '@/stores/toast'
import { EMPTY_PLACEHOLDER, formatDateTime, formatNumber, formatTime } from '@/utils/format'

const users = ref<AdminUser[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const loading = ref(false)
const lastLoadedAt = ref<number | null>(null)

const keyword = ref('')
const planCode = ref('')
const status = ref<AdminUserStatus | ''>('')

const plans = ref<Plan[]>([])
const plansLoading = ref(false)
const plansFailed = ref(false)

const errorTitle = ref('')
const errorMessage = ref('')
const errorHint = ref('')
const errorRetryable = ref(false)

const detailOpen = ref(false)
const detailUserId = ref<number | null>(null)

let loadSequence = 0

const hasUsers = computed(() => users.value.length > 0)
const hasFilters = computed(
  () => keyword.value.trim() !== '' || planCode.value !== '' || status.value !== '',
)
const listUnavailable = computed(() => Boolean(errorTitle.value) && !hasUsers.value)
const lastLoadedText = computed(() =>
  lastLoadedAt.value ? formatTime(lastLoadedAt.value) : '尚未同步',
)

const statusOptions: Array<{ value: AdminUserStatus | ''; label: string }> = [
  { value: '', label: '全部状态' },
  { value: 'ACTIVE', label: '正常' },
  { value: 'DISABLED', label: '已禁用' },
]

function clearError(): void {
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''
  errorRetryable.value = false
}

async function loadUsers(options: { silent?: boolean } = {}): Promise<void> {
  const sequence = (loadSequence += 1)
  loading.value = true
  if (!options.silent) clearError()
  try {
    const result = await adminApi.listUsers({
      keyword: keyword.value.trim(),
      planCode: planCode.value,
      status: status.value,
      page: page.value,
      size: size.value,
    })
    if (sequence !== loadSequence) return
    users.value = result.items
    total.value = result.total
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

async function loadPlans(): Promise<void> {
  plansLoading.value = true
  plansFailed.value = false
  try {
    plans.value = await adminApi.listPlans()
  } catch (cause) {
    plansFailed.value = true
    plans.value = []
    const display = toErrorDisplay(cause)
    pushToast({
      kind: 'warning',
      title: '套餐列表加载失败',
      message: `${display.message}；套餐筛选与用户套餐切换暂不可用。`,
    })
  } finally {
    plansLoading.value = false
  }
}

function applyFilters(): void {
  page.value = 1
  void loadUsers()
}

function resetFilters(): void {
  keyword.value = ''
  planCode.value = ''
  status.value = ''
  page.value = 1
  void loadUsers()
}

function changePage(next: number): void {
  if (next === page.value) return
  page.value = next
  void loadUsers()
}

function changeSize(next: number): void {
  if (next === size.value) return
  size.value = next
  page.value = 1
  void loadUsers()
}

function openDetail(user: AdminUser): void {
  detailUserId.value = user.id
  detailOpen.value = true
}

function closeDetail(): void {
  detailOpen.value = false
}

function handleUserUpdated(updated: AdminUser): void {
  // 状态筛选下修改后该行可能不再匹配，直接静默刷新当前页
  const index = users.value.findIndex((user) => user.id === updated.id)
  if (index >= 0) users.value.splice(index, 1, updated)
  void loadUsers({ silent: true })
}

function emailVerifiedBadge(user: AdminUser): string {
  return user.emailVerified ? '邮箱已验证' : '邮箱未验证'
}

onMounted(() => {
  void loadUsers()
  void loadPlans()
})
</script>

<template>
  <div class="page">
    <div class="page__head">
      <div>
        <h2 class="page__title">客户用户</h2>
        <p class="page__desc">
          管理客户门户的注册用户：查看套餐与应用、启停账号、切换套餐；套餐切换会同步该用户自助创建的应用配置。
          <span class="page__updated">最近同步 {{ lastLoadedText }}</span>
        </p>
      </div>
      <div class="page__head-actions">
        <span class="page__counts">共 {{ formatNumber(total) }} 个用户</span>
        <button
          type="button"
          class="ui-btn ui-btn--outline ui-btn--sm"
          :disabled="loading"
          @click="loadUsers()"
        >
          <RefreshCw :size="15" :class="{ spin: loading }" aria-hidden="true" />
          {{ loading ? '刷新中…' : '刷新列表' }}
        </button>
      </div>
    </div>

    <form class="ui-toolbar" role="search" @submit.prevent="applyFilters">
      <div class="ui-toolbar__field ui-toolbar__field--grow">
        <label class="ui-label" for="user-filter-keyword">关键词</label>
        <input
          id="user-filter-keyword"
          v-model="keyword"
          class="ui-input"
          type="search"
          autocomplete="off"
          placeholder="搜索邮箱 / 昵称，回车查询"
        />
      </div>

      <div class="ui-toolbar__field ui-toolbar__field--md">
        <label class="ui-label" for="user-filter-plan">套餐</label>
        <select
          id="user-filter-plan"
          v-model="planCode"
          class="ui-select"
          :disabled="plansFailed || plansLoading"
        >
          <option value="">全部套餐</option>
          <option v-for="plan in plans" :key="plan.code" :value="plan.code">
            {{ plan.name }}（{{ plan.code }}）
          </option>
        </select>
      </div>

      <div class="ui-toolbar__field ui-toolbar__field--sm">
        <label class="ui-label" for="user-filter-status">状态</label>
        <select id="user-filter-status" v-model="status" class="ui-select">
          <option v-for="option in statusOptions" :key="option.value" :value="option.value">
            {{ option.label }}
          </option>
        </select>
      </div>

      <div class="ui-toolbar__actions">
        <button type="submit" class="ui-btn ui-btn--primary ui-btn--sm" :disabled="loading">
          <Search :size="14" aria-hidden="true" />
          查询
        </button>
        <button
          type="button"
          class="ui-btn ui-btn--outline ui-btn--sm"
          :disabled="loading || !hasFilters"
          @click="resetFilters"
        >
          <RotateCcw :size="14" aria-hidden="true" />
          重置
        </button>
      </div>

      <p v-if="plansFailed" class="ui-toolbar__error" role="alert">
        套餐列表加载失败，套餐筛选与用户套餐切换暂不可用。
      </p>
    </form>

    <ErrorState
      v-if="errorTitle && !listUnavailable && hasUsers"
      :title="errorTitle"
      :message="errorMessage"
      :hint="errorHint"
      :retryable="errorRetryable"
      :retrying="loading"
      @retry="loadUsers()"
    />

    <section class="ui-card" aria-labelledby="users-table-title">
      <div class="ui-card__header">
        <div>
          <h3 id="users-table-title" class="ui-card__title">用户列表</h3>
          <p class="ui-card__desc">
            按注册时间倒序；禁用用户只影响门户登录，其已有应用的接入不受影响。
          </p>
        </div>
      </div>

      <div class="ui-card__body">
        <div v-if="loading && !hasUsers" class="table-skeleton" aria-busy="true" aria-label="用户列表加载中">
          <SkeletonBlock height="40px" />
          <SkeletonBlock v-for="index in 6" :key="index" height="52px" />
        </div>

        <ErrorState
          v-else-if="listUnavailable"
          :title="errorTitle"
          :message="errorMessage"
          :hint="errorHint"
          :retryable="errorRetryable"
          :retrying="loading"
          @retry="loadUsers()"
        />

        <EmptyState
          v-else-if="!hasUsers"
          :title="hasFilters ? '没有符合条件的用户' : '暂无客户用户'"
          :description="
            hasFilters
              ? '请调整关键词、套餐或状态筛选后重试。'
              : '客户在门户自助注册后会出现在这里；也可以直接调整套餐与应用归属。'
          "
        >
          <button v-if="hasFilters" type="button" class="ui-btn ui-btn--outline ui-btn--sm" @click="resetFilters">
            <RotateCcw :size="14" aria-hidden="true" />
            清空筛选
          </button>
        </EmptyState>

        <template v-else>
          <div class="ui-table-wrap" :aria-busy="loading">
            <table class="ui-table users-table">
              <caption class="sr-only">
                客户用户列表，包含邮箱、昵称、套餐、应用数、状态、注册时间、最近登录与详情操作
              </caption>
              <colgroup>
                <col class="users-col--email" />
                <col class="users-col--nickname" />
                <col class="users-col--plan" />
                <col class="users-col--apps" />
                <col class="users-col--status" />
                <col class="users-col--created" />
                <col class="users-col--login" />
                <col class="users-col--actions" />
              </colgroup>
              <thead>
                <tr>
                  <th scope="col">邮箱</th>
                  <th scope="col">昵称</th>
                  <th scope="col">套餐</th>
                  <th scope="col" class="num">应用数</th>
                  <th scope="col">状态</th>
                  <th scope="col">注册时间</th>
                  <th scope="col">最近登录</th>
                  <th scope="col" class="users-table__actions-head">操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="user in users" :key="user.id">
                  <th scope="row" class="users-table__email">
                    <span class="mono">{{ user.email }}</span>
                    <span v-if="!user.emailVerified" class="ui-badge ui-badge--warn users-table__badge">
                      {{ emailVerifiedBadge(user) }}
                    </span>
                  </th>
                  <td>{{ user.nickname || EMPTY_PLACEHOLDER }}</td>
                  <td>
                    <span class="plan-cell">
                      <span>{{ user.planName || EMPTY_PLACEHOLDER }}</span>
                      <span class="plan-cell__code mono">{{ user.planCode }}</span>
                    </span>
                  </td>
                  <td class="num">{{ formatNumber(user.appCount) }}</td>
                  <td>
                    <span class="ui-badge" :class="user.status === 'ACTIVE' ? 'ui-badge--up' : 'ui-badge--down'">
                      <span class="ui-dot" aria-hidden="true" />
                      {{ userStatusLabel(user.status) }}
                    </span>
                  </td>
                  <td class="mono when-cell">{{ formatDateTime(user.createdAt) }}</td>
                  <td class="mono when-cell">
                    {{ user.lastLoginAt ? formatDateTime(user.lastLoginAt) : '从未登录' }}
                  </td>
                  <td>
                    <div class="ui-table__actions">
                      <button
                        type="button"
                        class="ui-btn ui-btn--outline ui-btn--sm"
                        :aria-label="`查看用户 ${user.email} 的详情`"
                        @click="openDetail(user)"
                      >
                        <Eye :size="14" aria-hidden="true" />
                        详情
                      </button>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>

          <TablePagination
            :page="page"
            :size="size"
            :total="total"
            :disabled="loading"
            @update:page="changePage"
            @update:size="changeSize"
          />
        </template>

        <p class="table-hint">
          <Users :size="14" aria-hidden="true" />
          用户数据来自客户门户注册；应用归属与来源可在「应用」页按归属用户 / 来源筛选后查看。
        </p>
      </div>
    </section>

    <UserDetailDialog
      :open="detailOpen"
      :user-id="detailUserId"
      :plans="plans"
      @close="closeDetail"
      @updated="handleUserUpdated"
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
  gap: var(--space-sm);
}

.page__counts {
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
  margin-right: var(--space-xs);
}

.table-skeleton {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
}

.users-table {
  table-layout: fixed;
  width: 100%;
  min-width: 0;
}

/* 列宽按比例分配，桌面端撑满卡片、不出现横向滚动条 */
.users-col--email { width: 18%; }
.users-col--nickname { width: 10%; }
.users-col--plan { width: 10%; }
.users-col--apps { width: 7%; }
.users-col--status { width: 9%; }
.users-col--created { width: 15%; }
.users-col--login { width: 15%; }
.users-col--actions { width: 16%; }

.users-table th,
.users-table td {
  padding-left: 12px;
  padding-right: 12px;
  overflow-wrap: anywhere;
}

.users-table__email {
  text-align: left;
  font-weight: 500;
  color: var(--color-foreground);
  background: transparent;
  border-bottom: 1px solid var(--color-border);
  letter-spacing: 0;
  text-transform: none;
  white-space: nowrap;
}

.users-table__badge {
  margin-left: var(--space-xs);
  font-size: 11px;
}

.users-table__actions-head {
  text-align: right;
}

.plan-cell {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.plan-cell__code {
  color: var(--color-muted-foreground);
  font-size: 11px;
}

.when-cell {
  white-space: nowrap;
  font-size: var(--text-xs);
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

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 1099.98px) {
  /* 窄屏保留横向滚动，避免多列被压得不可读 */
  .users-table {
    min-width: 900px;
    table-layout: auto;
  }
}

@media (max-width: 720px) {
  .page__head {
    align-items: flex-start;
  }
}
</style>
