<script setup lang="ts">
import { computed, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ArrowRight, KeyRound, LoaderCircle, ShieldAlert } from 'lucide-vue-next'
import AuthCard from '@/components/ui/AuthCard.vue'
import PasswordField from '@/components/ui/PasswordField.vue'
import { PortalErrorCode, isPortalApiError, toErrorDisplay } from '@/api/errors'
import { CaptchaCancelledError, CaptchaOpenError, openCaptcha } from '@/services/captcha'
import { useSession } from '@/stores/session'
import { pushToast } from '@/stores/toast'
import { validateEmail } from '@/utils/validation'

const route = useRoute()
const router = useRouter()
const { signIn, refresh } = useSession()

const email = ref('')
const password = ref('')
const busy = ref(false)
const checkingCaptcha = ref(false)
const emailError = ref('')
const passwordError = ref('')
const errorTitle = ref('')
const errorMessage = ref('')
const errorHint = ref('')
const captchaRequired = ref(false)

const canSubmit = computed(() => !busy.value && !checkingCaptcha.value)

function redirectTarget(): string {
  const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
  if (redirect.startsWith('/') && !redirect.startsWith('//')) return redirect
  return '/console'
}

async function onSuccess(): Promise<void> {
  // 登录/注册响应中的 plan 是精简版，先刷新 /auth/me 获取完整套餐后进入控制台
  await refresh().catch(() => false)
  pushToast({ kind: 'success', title: '登录成功', message: '欢迎回到 CikVerify 控制台。' })
  void router.replace(redirectTarget())
}

function showError(error: unknown): void {
  const display = toErrorDisplay(error)
  errorTitle.value = display.title
  errorMessage.value = display.message
  errorHint.value = display.hint ?? ''
  captchaRequired.value = display.captchaRequired
}

function clearError(): void {
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''
  captchaRequired.value = false
}

async function askCaptcha(): Promise<string | null> {
  checkingCaptcha.value = true
  try {
    return await openCaptcha()
  } catch (error) {
    if (error instanceof CaptchaCancelledError) {
      pushToast({ kind: 'info', title: '已取消人机验证', message: '完成验证后才能继续登录。' })
      return null
    }
    if (error instanceof CaptchaOpenError) {
      pushToast({ kind: 'error', title: '人机验证未完成', message: error.message })
      return null
    }
    pushToast({ kind: 'error', title: '人机验证未完成', message: '请稍后重试。' })
    return null
  } finally {
    checkingCaptcha.value = false
  }
}

async function submitWithCaptcha(): Promise<void> {
  const ticket = await askCaptcha()
  if (!ticket) return
  busy.value = true
  clearError()
  try {
    await signIn(email.value.trim(), password.value, ticket)
    await onSuccess()
  } catch (error) {
    showError(error)
  } finally {
    busy.value = false
  }
}

async function submit(): Promise<void> {
  if (busy.value) return
  clearError()
  emailError.value = validateEmail(email.value)
  passwordError.value = password.value ? '' : '请输入密码。'
  if (emailError.value || passwordError.value) return

  busy.value = true
  try {
    await signIn(email.value.trim(), password.value)
    await onSuccess()
  } catch (error) {
    if (isPortalApiError(error) && error.code === PortalErrorCode.CAPTCHA_REQUIRED) {
      busy.value = false
      // 风控触发：自动弹线上验证码，完成后重试一次登录
      await submitWithCaptcha()
      return
    }
    showError(error)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <AuthCard
    title="登录 CikVerify"
    description="使用注册邮箱登录客户控制台，管理应用、密钥与用量。"
  >
    <div v-if="errorTitle" class="ui-notice ui-notice--danger" role="alert">
      <ShieldAlert :size="18" aria-hidden="true" />
      <div>
        <p class="ui-notice__title">{{ errorTitle }}</p>
        <p class="ui-notice__text">{{ errorMessage }}</p>
        <p v-if="errorHint" class="ui-notice__text">{{ errorHint }}</p>
        <button
          v-if="captchaRequired"
          type="button"
          class="ui-btn ui-btn--secondary ui-btn--sm login__captcha-retry"
          :disabled="checkingCaptcha"
          @click="submitWithCaptcha"
        >
          <LoaderCircle v-if="checkingCaptcha" :size="14" class="login__spin" aria-hidden="true" />
          <KeyRound v-else :size="14" aria-hidden="true" />
          {{ checkingCaptcha ? '正在打开验证码…' : '完成人机验证并重试' }}
        </button>
      </div>
    </div>

    <form class="login__form" novalidate @submit.prevent="submit">
      <div>
        <label for="login-email" class="ui-label">邮箱<span class="ui-required" aria-hidden="true">*</span></label>
        <input
          id="login-email"
          v-model="email"
          type="email"
          class="ui-input"
          :class="{ 'ui-input--invalid': emailError }"
          placeholder="you@example.com"
          autocomplete="email"
          inputmode="email"
          :aria-invalid="emailError ? 'true' : undefined"
          :aria-describedby="emailError ? 'login-email-error' : undefined"
          @blur="emailError = validateEmail(email)"
        />
        <p v-if="emailError" id="login-email-error" class="ui-field-error">{{ emailError }}</p>
      </div>

      <PasswordField
        v-model="password"
        label="密码"
        placeholder="请输入登录密码"
        autocomplete="current-password"
        required
        :error="passwordError"
      />

      <div class="login__row">
        <RouterLink :to="{ name: 'forgot-password' }" class="login__link">忘记密码？</RouterLink>
      </div>

      <button type="submit" class="ui-btn ui-btn--primary ui-btn--lg ui-btn--block" :disabled="!canSubmit">
        <LoaderCircle v-if="busy" :size="17" class="login__spin" aria-hidden="true" />
        {{ busy ? '登录中…' : '登录' }}
        <ArrowRight v-if="!busy" :size="17" aria-hidden="true" />
      </button>
    </form>

    <p class="login__hint">
      连续输错 3 次后会要求完成人机验证，5 次后临时锁定 15 分钟。
    </p>

    <template #footer>
      还没有账号？
      <RouterLink :to="{ name: 'register' }">免费注册</RouterLink>
    </template>
  </AuthCard>
</template>

<style scoped>
.login__form {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.login__row {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  margin-top: calc(-1 * var(--space-sm));
}

.login__link {
  font-size: var(--text-sm);
}

.login__hint {
  color: var(--color-text-subtle);
  font-size: var(--text-xs);
  line-height: 1.7;
  text-align: center;
}

.login__captcha-retry {
  margin-top: var(--space-sm);
}

.login__spin {
  animation: login-spin 0.9s linear infinite;
}

@keyframes login-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .login__spin {
    animation: none;
  }
}
</style>
