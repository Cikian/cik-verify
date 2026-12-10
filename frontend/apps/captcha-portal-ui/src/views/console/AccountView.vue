<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  BadgeCheck,
  Clock3,
  KeyRound,
  LoaderCircle,
  LogOut,
  Mail,
  ShieldAlert,
  ShieldCheck,
  UserRound,
} from 'lucide-vue-next'
import ConfirmDialog from '@/components/ui/ConfirmDialog.vue'
import Pager from '@/components/ui/Pager.vue'
import PasswordField from '@/components/ui/PasswordField.vue'
import StatePanel from '@/components/ui/StatePanel.vue'
import { PortalErrorCode, isPortalApiError, toErrorDisplay } from '@/api/errors'
import { changePassword, fetchAudit, logoutAll } from '@/api/portal'
import type { AuditItem } from '@/api/types'
import { useSession } from '@/stores/session'
import { pushToast } from '@/stores/toast'
import { formatDateTime } from '@/utils/format'
import { validatePassword } from '@/utils/validation'

const router = useRouter()
const { user, plan, sessionExpiresAt, clearSession } = useSession()

const audit = ref<AuditItem[]>([])
const auditLoading = ref(true)
const auditError = ref('')

/* ---- 最近操作分页（客户端） ---- */
const auditPage = ref(1)
const auditPageSize = ref(10)
const pagedAudit = computed(() => {
  const start = (auditPage.value - 1) * auditPageSize.value
  return audit.value.slice(start, start + auditPageSize.value)
})
watch(
  () => audit.value.length,
  () => {
    auditPage.value = 1
  },
)
function changeAuditPage(next: number): void {
  auditPage.value = next
}
function changeAuditPageSize(next: number): void {
  auditPageSize.value = next
  auditPage.value = 1
}

const currentPassword = ref('')
const newPassword = ref('')
const confirmPassword = ref('')
const passwordErrors = reactive({ current: '', next: '', confirm: '' })
const passwordBusy = ref(false)
const passwordErrorTitle = ref('')
const passwordErrorMessage = ref('')

const logoutAllOpen = ref(false)
const logoutAllBusy = ref(false)

const emailVerified = computed(() => user.value?.emailVerified !== false)
const sessionExpiry = computed(() => formatDateTime(sessionExpiresAt.value))

async function loadAudit(): Promise<void> {
  auditLoading.value = true
  auditError.value = ''
  try {
    audit.value = await fetchAudit(50)
  } catch (err) {
    auditError.value = toErrorDisplay(err).message
  } finally {
    auditLoading.value = false
  }
}

function clearPasswordErrors(): void {
  passwordErrors.current = ''
  passwordErrors.next = ''
  passwordErrors.confirm = ''
  passwordErrorTitle.value = ''
  passwordErrorMessage.value = ''
}

async function submitPassword(): Promise<void> {
  if (passwordBusy.value) return
  clearPasswordErrors()
  passwordErrors.current = currentPassword.value ? '' : '请输入当前密码。'
  passwordErrors.next = validatePassword(newPassword.value)
  passwordErrors.confirm =
    confirmPassword.value === newPassword.value ? '' : '两次输入的新密码不一致。'
  if (passwordErrors.current || passwordErrors.next || passwordErrors.confirm) return

  passwordBusy.value = true
  try {
    await changePassword({
      currentPassword: currentPassword.value,
      newPassword: newPassword.value,
    })
    pushToast({
      kind: 'success',
      title: '密码已修改',
      message: '其他设备的会话已退出，当前会话保持登录。',
    })
    currentPassword.value = ''
    newPassword.value = ''
    confirmPassword.value = ''
    void loadAudit()
  } catch (err) {
    if (isPortalApiError(err) && err.code === PortalErrorCode.CREDENTIALS_INVALID) {
      passwordErrors.current = '当前密码不正确。'
      return
    }
    const display = toErrorDisplay(err)
    passwordErrorTitle.value = display.title
    passwordErrorMessage.value = display.message
  } finally {
    passwordBusy.value = false
  }
}

function askLogoutAll(): void {
  logoutAllOpen.value = true
}

async function confirmLogoutAll(): Promise<void> {
  if (logoutAllBusy.value) return
  logoutAllBusy.value = true
  try {
    await logoutAll()
    clearSession()
    logoutAllOpen.value = false
    pushToast({ kind: 'info', title: '已退出所有设备', message: '请重新登录以继续使用控制台。' })
    void router.replace({ name: 'login' })
  } catch (err) {
    const display = toErrorDisplay(err)
    pushToast({ kind: 'error', title: display.title, message: display.message })
  } finally {
    logoutAllBusy.value = false
  }
}

onMounted(loadAudit)
</script>

<template>
  <div class="account">
    <header class="account__head">
      <h2 class="account__title">账户设置</h2>
      <p class="account__desc">查看账号资料、修改密码、管理登录会话，并核对最近的安全操作记录。</p>
    </header>

    <div class="account__grid">
      <div class="account__col">
        <!-- 账号资料 -->
        <section class="account-card ui-card">
          <header class="account-card__head">
            <div>
              <h3 class="account-card__title">账号资料</h3>
              <p class="account-card__desc">邮箱为登录凭证，当前不支持修改。</p>
            </div>
            <span class="account-card__avatar" aria-hidden="true">
              {{ (user?.nickname || user?.email || 'C').slice(0, 1).toUpperCase() }}
            </span>
          </header>

          <dl class="account-kv">
            <div>
              <dt><Mail :size="14" aria-hidden="true" />邮箱</dt>
              <dd>
                {{ user?.email || '—' }}
                <span
                  class="ui-badge"
                  :class="emailVerified ? 'ui-badge--success' : 'ui-badge--warning'"
                >
                  <BadgeCheck :size="12" aria-hidden="true" />
                  {{ emailVerified ? '已验证' : '未验证' }}
                </span>
              </dd>
            </div>
            <div>
              <dt><UserRound :size="14" aria-hidden="true" />昵称</dt>
              <dd>{{ user?.nickname || '—' }}</dd>
            </div>
            <div>
              <dt><ShieldCheck :size="14" aria-hidden="true" />当前套餐</dt>
              <dd>{{ plan?.name || '体验版' }}</dd>
            </div>
            <div>
              <dt><Clock3 :size="14" aria-hidden="true" />注册时间</dt>
              <dd>{{ formatDateTime(user?.createdAt) }}</dd>
            </div>
            <div>
              <dt><Clock3 :size="14" aria-hidden="true" />最近登录</dt>
              <dd>{{ formatDateTime(user?.lastLoginAt) }}</dd>
            </div>
            <div>
              <dt><KeyRound :size="14" aria-hidden="true" />会话到期</dt>
              <dd>{{ sessionExpiry }}</dd>
            </div>
          </dl>
        </section>

        <!-- 会话安全 -->
        <section class="account-card ui-card">
          <header class="account-card__head">
            <div>
              <h3 class="account-card__title">登录会话</h3>
              <p class="account-card__desc">
                门户使用 HttpOnly Cookie 会话，有效期 7 天，不会自动续期。
              </p>
            </div>
          </header>

          <div class="account-session">
            <div class="ui-notice">
              <ShieldCheck :size="18" aria-hidden="true" />
              <div>
                <p class="ui-notice__title">退出所有设备</p>
                <p class="ui-notice__text">
                  立即删除该账号的全部会话（包括当前浏览器），所有设备都需要重新登录。
                  此操作不会修改密码。
                </p>
              </div>
            </div>
            <button type="button" class="ui-btn ui-btn--danger" @click="askLogoutAll">
              <LogOut :size="16" aria-hidden="true" />
              退出所有设备
            </button>
          </div>
        </section>

        <!-- 最近操作 -->
        <section class="account-card ui-card">
          <header class="account-card__head">
            <div>
              <h3 class="account-card__title">最近操作</h3>
              <p class="account-card__desc">账号安全与操作记录（最多 50 条）</p>
            </div>
            <button type="button" class="ui-btn ui-btn--ghost ui-btn--sm" @click="loadAudit">
              刷新
            </button>
          </header>

          <StatePanel
            :loading="auditLoading"
            :error="auditError"
            :empty="!auditLoading && !auditError && audit.length === 0"
            empty-title="暂无操作记录"
            empty-desc="创建应用、轮换密钥、修改密码等操作会记录在这里。"
            min-height="140px"
            @retry="loadAudit"
          >
            <ul class="audit-list">
              <li v-for="item in pagedAudit" :key="`${item.action}-${item.createdAt}`" class="audit-row">
                <span class="audit-row__badge" aria-hidden="true">
                  <ShieldCheck :size="14" />
                </span>
                <div class="audit-row__main">
                  <p class="audit-row__label">{{ item.actionLabel }}</p>
                  <p class="audit-row__meta">
                    <span class="mono">{{ item.target }}</span>
                    <span class="audit-row__ip mono">{{ item.ip }}</span>
                  </p>
                </div>
                <time class="audit-row__time">{{ formatDateTime(item.createdAt) }}</time>
              </li>
            </ul>

            <Pager
              v-if="audit.length > 0"
              :page="auditPage"
              :size="auditPageSize"
              :total="audit.length"
              :disabled="auditLoading"
              @update:page="changeAuditPage"
              @update:size="changeAuditPageSize"
            />
          </StatePanel>
        </section>
      </div>

      <!-- 修改密码 -->
      <div class="account__col">
        <section class="account-card ui-card">
          <header class="account-card__head">
            <div>
              <h3 class="account-card__title">修改密码</h3>
              <p class="account-card__desc">
                修改成功后，其他设备的会话会被删除，当前会话保持登录。
              </p>
            </div>
          </header>

          <div v-if="passwordErrorTitle" class="ui-notice ui-notice--danger" role="alert">
            <ShieldAlert :size="18" aria-hidden="true" />
            <div>
              <p class="ui-notice__title">{{ passwordErrorTitle }}</p>
              <p class="ui-notice__text">{{ passwordErrorMessage }}</p>
            </div>
          </div>

          <form class="account-form" novalidate @submit.prevent="submitPassword">
            <PasswordField
              v-model="currentPassword"
              label="当前密码"
              placeholder="请输入当前登录密码"
              autocomplete="current-password"
              required
              :error="passwordErrors.current"
            />
            <PasswordField
              v-model="newPassword"
              label="新密码"
              placeholder="8~64 位，至少包含字母和数字"
              autocomplete="new-password"
              required
              :error="passwordErrors.next"
            />
            <PasswordField
              v-model="confirmPassword"
              label="确认新密码"
              placeholder="再次输入新密码"
              autocomplete="new-password"
              required
              :error="passwordErrors.confirm"
            />

            <button type="submit" class="ui-btn ui-btn--primary ui-btn--block" :disabled="passwordBusy">
              <LoaderCircle v-if="passwordBusy" :size="16" class="account__spin" aria-hidden="true" />
              <KeyRound v-else :size="16" aria-hidden="true" />
              {{ passwordBusy ? '提交中…' : '更新密码' }}
            </button>
          </form>
        </section>

        <section class="account-tips ui-card">
          <h3 class="account-tips__title">账号安全建议</h3>
          <ul class="account-tips__list">
            <li>使用同时包含字母、数字与符号的长密码，不要与其他站点复用。</li>
            <li>appSecret 只放在后端环境变量或配置中心，不要提交到 Git。</li>
            <li>发现异常用量时，可在应用详情中立即停用应用并轮换 secret。</li>
            <li>定期查看「最近操作」与「用量统计」，确认没有未预期的调用。</li>
          </ul>
        </section>
      </div>
    </div>

    <ConfirmDialog
      :open="logoutAllOpen"
      title="退出所有设备"
      description="该账号的全部会话（包括当前浏览器）会立即失效，所有设备需要重新登录。"
      confirm-text="退出所有设备"
      tone="danger"
      :busy="logoutAllBusy"
      warning="此操作不可撤销，但不会修改密码。"
      @confirm="confirmLogoutAll"
      @cancel="logoutAllOpen = false"
    />
  </div>
</template>

<style scoped>
.account {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
}

.account__head {
  max-width: 72ch;
}

.account__title {
  font-size: var(--text-2xl);
}

.account__desc {
  margin-top: var(--space-xs);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.7;
}

.account__grid {
  display: grid;
  grid-template-columns: minmax(0, 1.2fr) minmax(0, 0.8fr);
  gap: var(--space-md);
  align-items: start;
}

.account__col {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
  min-width: 0;
}

.account-card {
  padding: var(--space-lg);
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.account-card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
}

.account-card__title {
  font-size: var(--text-md);
}

.account-card__desc {
  margin-top: 2px;
  color: var(--color-text-muted);
  font-size: var(--text-xs);
  line-height: 1.6;
}

.account-card__avatar {
  display: grid;
  place-items: center;
  width: 42px;
  height: 42px;
  flex: none;
  border-radius: 50%;
  background: var(--brand-gradient);
  color: #fff;
  font-weight: 600;
}

.account-kv {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-sm) var(--space-md);
  margin: 0;
}

.account-kv > div {
  padding: var(--space-sm) var(--space-md);
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-border);
  background: var(--color-surface-muted);
  min-width: 0;
}

.account-kv dt {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.account-kv dd {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-xs);
  margin: 3px 0 0;
  color: var(--color-text);
  font-size: var(--text-sm);
  overflow-wrap: anywhere;
}

.account-session {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
  align-items: flex-start;
}

.account-form {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.audit-list {
  display: flex;
  flex-direction: column;
}

.audit-row {
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
  padding-block: 10px;
  border-bottom: 1px solid var(--color-border);
}

.audit-row:last-child {
  border-bottom: none;
}

.audit-row__badge {
  display: grid;
  place-items: center;
  width: 28px;
  height: 28px;
  flex: none;
  border-radius: 50%;
  background: var(--color-success-bg);
  color: var(--color-success);
}

.audit-row__main {
  flex: 1;
  min-width: 0;
}

.audit-row__label {
  font-size: var(--text-sm);
}

.audit-row__meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-sm);
  margin-top: 2px;
  color: var(--color-text-subtle);
  font-size: 0.6875rem;
}

.audit-row__time {
  flex: none;
  color: var(--color-text-subtle);
  font-family: var(--font-mono);
  font-size: 0.6875rem;
}

.account-tips {
  padding: var(--space-lg);
}

.account-tips__title {
  font-size: var(--text-md);
}

.account-tips__list {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
  margin-top: var(--space-md);
  padding-left: 1.2em;
  list-style: disc;
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.7;
}

.account__spin {
  animation: account-spin 0.9s linear infinite;
}

@keyframes account-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 1023.98px) {
  .account__grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 560px) {
  .account-kv {
    grid-template-columns: 1fr;
  }

  .audit-row__time {
    display: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .account__spin {
    animation: none;
  }
}
</style>
