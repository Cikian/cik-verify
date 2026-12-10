<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowRight,
  Eye,
  EyeOff,
  Gauge,
  KeyRound,
  Loader2,
  ShieldCheck,
  TriangleAlert,
} from 'lucide-vue-next'
import { adminApi } from '@/api/admin'
import { isMockEnabled } from '@/api/client'
import { toErrorDisplay } from '@/api/errors'
import { useAuth } from '@/stores/auth'
import { pushToast } from '@/stores/toast'

const router = useRouter()
const route = useRoute()
const { login } = useAuth()

const usernameInput = ref('')
const passwordInput = ref('')
const showPassword = ref(false)
const submitting = ref(false)
const usernameField = ref<HTMLInputElement | null>(null)
const passwordField = ref<HTMLInputElement | null>(null)

const errorTitle = ref('')
const errorMessage = ref('')
const errorHint = ref('')

const mockMode = isMockEnabled()
const canSubmit = computed(() => !submitting.value)

onMounted(() => {
  usernameField.value?.focus()
})

function redirectTarget(): string {
  const raw = route.query.redirect
  const value = Array.isArray(raw) ? raw[0] : raw
  if (typeof value === 'string' && value.startsWith('/') && !value.startsWith('//') && value !== '/login') {
    return value
  }
  return '/'
}

function clearError(): void {
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''
}

async function onSubmit(): Promise<void> {
  if (submitting.value) return
  const username = usernameInput.value.trim()
  const password = passwordInput.value
  clearError()
  if (!username || !password) {
    errorTitle.value = '请输入用户名和密码'
    errorMessage.value = '账号由服务端管理员配置（CAPTCHA_ADMIN_USERNAME / CAPTCHA_ADMIN_PASSWORD）。'
    await nextTick()
    if (!username) usernameField.value?.focus()
    else passwordField.value?.focus()
    return
  }

  submitting.value = true
  try {
    const result = await adminApi.login(username, password)
    login(result.token, result.username)
    usernameInput.value = ''
    passwordInput.value = ''
    pushToast({
      kind: 'success',
      title: '登录成功',
      message: `欢迎，${result.username}；本次登录会话仅保存在 sessionStorage，关闭标签页即失效。`,
    })
    await router.replace(redirectTarget())
  } catch (error) {
    const display = toErrorDisplay(error)
    errorTitle.value = display.title
    errorMessage.value = display.message
    errorHint.value = display.hint ?? ''
    await nextTick()
    passwordField.value?.focus()
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="login">
    <section class="login__brand" aria-labelledby="login-brand-title">
      <div class="login__brand-inner">
        <div class="login__logo-row">
          <svg class="login__logo" viewBox="0 0 64 64" role="img" aria-label="CikVerify 管理控制台">
            <rect width="64" height="64" rx="14" fill="#1E293B" />
            <path
              d="M18 40V24a4 4 0 0 1 4-4h20a4 4 0 0 1 4 4v16a4 4 0 0 1-4 4H22a4 4 0 0 1-4-4Z"
              fill="none"
              stroke="#F8FAFC"
              stroke-width="3"
            />
            <path
              d="M24 33h8l4-5"
              fill="none"
              stroke="#22C55E"
              stroke-width="3"
              stroke-linecap="round"
              stroke-linejoin="round"
            />
            <circle cx="40" cy="28" r="3.5" fill="#22C55E" />
          </svg>
          <span class="login__brand-chip mono">Admin API v1</span>
        </div>

        <h1 id="login-brand-title" class="login__brand-title">
          CikVerify<br />管理控制台
        </h1>
        <p class="login__brand-desc">
          行为验证码服务的独立管理面，用于应用启停、密钥轮换与用量观测。管理接口只在内网 / 独立端口暴露。
        </p>

        <ul class="login__features">
          <li>
            <ShieldCheck :size="18" aria-hidden="true" />
            <div>
              <p class="login__feature-title">独立管理端口</p>
              <p class="login__feature-desc">业务端口上的 /admin/** 一律 404，管理请求只到管理端口。</p>
            </div>
          </li>          <li>
            <KeyRound :size="18" aria-hidden="true" />
            <div>
              <p class="login__feature-title">登录会话隔离</p>
              <p class="login__feature-desc">用户名密码登录后签发的会话 token 仅存 sessionStorage，关闭标签页即失效。</p>
            </div>
          </li>
          <li>
            <Gauge :size="18" aria-hidden="true" />
            <div>
              <p class="login__feature-title">可观测的配额</p>
              <p class="login__feature-desc">按应用查看 challenge / verify 日用量，最长回溯 31 天。</p>
            </div>
          </li>
        </ul>

      </div>
    </section>

    <section class="login__panel" aria-labelledby="login-form-title">
      <div class="login__card ui-card">
        <div class="login__card-body">
          <header class="login__header">
            <p class="login__eyebrow mono">CIKVERIFY ADMIN</p>
            <h2 id="login-form-title" class="login__title">登录管理端</h2>
          </header>

          <p v-if="mockMode" class="login__mock-note" role="status">
            <span class="ui-badge ui-badge--warn">离线 Mock 模式</span>
            <span>未连接真实服务端：任意用户名 + 6 位以上密码即可登录（VITE_USE_MOCK=true）。</span>
          </p>

          <form class="login__form" novalidate @submit.prevent="onSubmit">
            <div>
              <label class="ui-label" for="admin-username">用户名</label>
              <input
                id="admin-username"
                ref="usernameField"
                v-model="usernameInput"
                class="ui-input"
                :class="{ 'ui-input--invalid': Boolean(errorTitle) }"
                type="text"
                name="username"
                placeholder="请输入管理员用户名"
                autocomplete="username"
                autocapitalize="off"
                spellcheck="false"
                :aria-invalid="Boolean(errorTitle)"
                aria-describedby="admin-username-hint"
                :disabled="submitting"
                @input="clearError"
              />
            </div>

            <div>
              <label class="ui-label" for="admin-password">密码</label>
              <div class="login__password-row">
                <input
                  id="admin-password"
                  ref="passwordField"
                  v-model="passwordInput"
                  class="ui-input login__password-input"
                  :class="{ 'ui-input--invalid': Boolean(errorTitle) }"
                  :type="showPassword ? 'text' : 'password'"
                  name="password"
                  placeholder="请输入管理员密码"
                  autocomplete="current-password"
                  :aria-invalid="Boolean(errorTitle)"
                  aria-describedby="admin-password-hint"
                  :disabled="submitting"
                  @input="clearError"
                />
                <button
                  type="button"
                  class="ui-btn ui-btn--ghost ui-btn--icon login__password-toggle"
                  :aria-label="showPassword ? '隐藏密码' : '显示密码'"
                  :aria-pressed="showPassword"
                  tabindex="0"
                  @click="showPassword = !showPassword"
                >
                  <EyeOff v-if="showPassword" :size="18" aria-hidden="true" />
                  <Eye v-else :size="18" aria-hidden="true" />
                </button>
              </div>
            </div>

            <div v-if="errorTitle" class="login__error" role="alert">
              <TriangleAlert :size="18" aria-hidden="true" />
              <div>
                <p class="login__error-title">{{ errorTitle }}</p>
                <p class="login__error-message">{{ errorMessage }}</p>
                <p v-if="errorHint" class="login__error-hint">{{ errorHint }}</p>
              </div>
            </div>

            <button
              type="submit"
              class="ui-btn ui-btn--primary ui-btn--block login__submit"
              :disabled="!canSubmit"
            >
              <Loader2 v-if="submitting" :size="16" class="spin" aria-hidden="true" />
              <span>{{ submitting ? '正在登录…' : '登录' }}</span>
              <ArrowRight v-if="!submitting" :size="16" aria-hidden="true" />
            </button>

            <p class="login__secure-note">
              <ShieldCheck :size="14" aria-hidden="true" />
              连续登录失败会被临时锁定；IP 不在白名单会被服务端拒绝。
            </p>
          </form>
        </div>
      </div>

      <p class="login__foot">
        CikVerify 管理控制台 · 仅限运维人员使用
      </p>
    </section>
  </div>
</template>

<style scoped>
.login {
  min-height: 100vh;
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 0.95fr);
  gap: var(--space-2xl);
  align-items: center;
  padding: var(--space-2xl) clamp(var(--space-lg), 5vw, 80px);
  max-width: 1320px;
  margin: 0 auto;
}

.login__brand {
  min-width: 0;
}

.login__brand-inner {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
  max-width: 520px;
}

.login__logo-row {
  display: flex;
  align-items: center;
  gap: var(--space-md);
}

.login__logo {
  width: 52px;
  height: 52px;
  border-radius: 14px;
  box-shadow: var(--shadow-md);
}

.login__brand-chip {
  display: inline-flex;
  align-items: center;
  padding: 3px 10px;
  border-radius: var(--radius-pill);
  border: 1px solid var(--color-border);
  background: var(--color-card);
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.login__brand-title {
  font-size: clamp(2rem, 4vw, var(--text-3xl));
  line-height: 1.18;
  letter-spacing: -0.02em;
}

.login__brand-desc {
  color: var(--color-muted-foreground);
  max-width: 46ch;
}

.login__features {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
  margin: 0;
  padding: 0;
  list-style: none;
}

.login__features li {
  display: flex;
  gap: var(--space-sm);
  align-items: flex-start;
  padding: var(--space-sm) var(--space-md);
  border-radius: var(--radius-md);
  border: 1px solid var(--color-border);
  background: var(--color-card);
  -webkit-backdrop-filter: blur(var(--glass-blur));
  backdrop-filter: blur(var(--glass-blur));
}

.login__features svg {
  flex: none;
  margin-top: 2px;
  color: var(--color-accent-strong);
}

.login__feature-title {
  font-weight: 600;
  font-size: var(--text-sm);
}

.login__feature-desc {
  margin-top: 2px;
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  line-height: 1.55;
}

.login__brand-foot {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.login__panel {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.login__card {
  width: 100%;
  max-width: 460px;
  margin-left: auto;
}

.login__card-body {
  padding: var(--space-xl);
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
}

.login__eyebrow {
  color: var(--color-accent-strong);
  font-size: 11px;
  letter-spacing: 0.14em;
}

.login__title {
  margin-top: var(--space-xs);
  font-size: var(--text-2xl);
}

.login__subtitle {
  margin-top: var(--space-sm);
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
}

.login__subtitle code {
  font-size: 0.92em;
  padding: 1px 5px;
  border-radius: 5px;
  background: var(--color-muted-solid);
}

.login__mock-note {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: var(--space-xs);
  padding: var(--space-sm) var(--space-md);
  border: 1px solid var(--status-warn-border);
  background: var(--status-warn-bg);
  border-radius: var(--radius-md);
  font-size: var(--text-xs);
  color: var(--color-foreground);
}

.login__form {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.login__password-row {
  position: relative;
  display: flex;
  align-items: center;
}

.login__password-input {
  padding-right: 46px;
}

.login__password-toggle {
  position: absolute;
  right: 2px;
  top: 50%;
  transform: translateY(-50%);
  min-width: 36px;
  min-height: 36px;
}

.login__error {
  display: flex;
  gap: var(--space-sm);
  padding: var(--space-sm) var(--space-md);
  border: 1px solid var(--status-down-border);
  background: var(--status-down-bg);
  border-radius: var(--radius-md);
  color: var(--status-down);
}

.login__error svg {
  flex: none;
  margin-top: 2px;
}

.login__error-title {
  font-weight: 600;
  font-size: var(--text-sm);
}

.login__error-message {
  margin-top: 2px;
  color: var(--color-foreground);
  font-size: var(--text-sm);
  overflow-wrap: anywhere;
}

.login__error-hint {
  margin-top: var(--space-xs);
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.login__submit {
  min-height: 44px;
  font-size: var(--text-base);
}

.login__secure-note {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.login__foot {
  max-width: 460px;
  margin-left: auto;
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  text-align: center;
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
  .login {
    grid-template-columns: minmax(0, 1fr);
    gap: var(--space-xl);
    padding: var(--space-xl) var(--space-lg);
    align-items: start;
  }

  .login__brand-inner {
    max-width: none;
    gap: var(--space-md);
  }

  .login__features {
    display: none;
  }

  .login__brand-title {
    font-size: var(--text-2xl);
  }

  .login__card {
    max-width: none;
    margin: 0;
  }

  .login__foot {
    max-width: none;
  }
}

@media (max-width: 520px) {
  .login {
    padding: var(--space-lg) var(--space-md) var(--space-xl);
  }

  .login__card-body {
    padding: var(--space-lg);
  }
}
</style>
