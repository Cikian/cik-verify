<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { ArrowRight, LoaderCircle, MailCheck, ShieldAlert } from 'lucide-vue-next'
import AuthCard from '@/components/ui/AuthCard.vue'
import PasswordField from '@/components/ui/PasswordField.vue'
import { PortalErrorCode, isPortalApiError, toErrorDisplay } from '@/api/errors'
import { sendEmailCode } from '@/api/portal'
import type { EmailCodeData } from '@/api/types'
import { useCountdown } from '@/composables/useCountdown'
import { CaptchaCancelledError, CaptchaOpenError, openCaptcha } from '@/services/captcha'
import { useSession } from '@/stores/session'
import { pushToast } from '@/stores/toast'
import { passwordStrength, validateEmail, validateEmailCode, validatePassword } from '@/utils/validation'

const router = useRouter()
const { signUp, refresh } = useSession()

const email = ref('')
const code = ref('')
const password = ref('')
const nickname = ref('')
const agreed = ref(false)

const errors = reactive({ email: '', code: '', password: '', agree: '' })
const sending = ref(false)
const submitting = ref(false)
const sent = ref(false)
const errorTitle = ref('')
const errorMessage = ref('')
const errorHint = ref('')
const codeInput = ref<HTMLInputElement | null>(null)

const { remaining, start: startCountdown } = useCountdown()

const strength = computed(() => passwordStrength(password.value))
const strengthClass = computed(() => `strength--${strength.value.level}`)
const sendLabel = computed(() => {
  if (sending.value) return '发送中…'
  if (remaining.value > 0) return `${remaining.value}s 后重发`
  return sent.value ? '重新发送' : '发送验证码'
})

function clearError(): void {
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''
}

function showError(error: unknown): void {
  const display = toErrorDisplay(error)
  errorTitle.value = display.title
  errorMessage.value = display.message
  errorHint.value = display.hint ?? ''
}

/** 发送验证码前先完成线上人机验证；用户取消或无资源时返回 null */
async function requestTicket(): Promise<string | null> {
  try {
    return await openCaptcha()
  } catch (error) {
    if (error instanceof CaptchaCancelledError) {
      pushToast({ kind: 'info', title: '已取消人机验证', message: '完成验证后才能发送验证码。' })
      return null
    }
    if (error instanceof CaptchaOpenError) {
      pushToast({ kind: 'error', title: '人机验证未完成', message: error.message })
      return null
    }
    pushToast({ kind: 'error', title: '人机验证未完成', message: '请稍后重试。' })
    return null
  }
}

function handleCodeSent(data: EmailCodeData): void {
  sent.value = true
  startCountdown(data.resendAfterSeconds || 60)
  pushToast({
    kind: 'success',
    title: '验证码已发送',
    message: `请查收邮箱，验证码 ${Math.round((data.expiresInSeconds || 600) / 60)} 分钟内有效。`,
  })
  requestAnimationFrame(() => codeInput.value?.focus())
}

function handleSendError(error: unknown): void {
  if (isPortalApiError(error) && error.code === PortalErrorCode.EMAIL_TAKEN) {
    errors.email = '该邮箱已注册，请直接登录或使用「忘记密码」。'
    return
  }
  if (isPortalApiError(error) && error.code === PortalErrorCode.RATE_LIMITED) {
    const wait = error.retryAfterSeconds ?? 60
    startCountdown(wait)
    errorTitle.value = '发送过于频繁'
    errorMessage.value = `同一邮箱 60 秒内只能发送 1 封，请在 ${wait} 秒后重试。`
    return
  }
  if (isPortalApiError(error) && error.code === PortalErrorCode.EMAIL_CODE_INVALID) {
    errorTitle.value = '验证码请求被拒绝'
    errorMessage.value = '人机验证 ticket 无效，请重新发送。'
    return
  }
  showError(error)
}

async function sendCode(): Promise<void> {
  if (sending.value || remaining.value > 0) return
  clearError()
  errors.email = validateEmail(email.value)
  if (errors.email) return

  sending.value = true
  try {
    const ticket = await requestTicket()
    if (!ticket) return

    let data: EmailCodeData
    try {
      data = await sendEmailCode({
        email: email.value.trim(),
        purpose: 'REGISTER',
        captchaTicket: ticket,
      })
    } catch (error) {
      // ticket 一次性：若已失效，重新验证一次再试
      if (isPortalApiError(error) && error.code === PortalErrorCode.CAPTCHA_TICKET_INVALID) {
        const retryTicket = await requestTicket()
        if (!retryTicket) return
        data = await sendEmailCode({
          email: email.value.trim(),
          purpose: 'REGISTER',
          captchaTicket: retryTicket,
        })
      } else {
        throw error
      }
    }
    handleCodeSent(data)
  } catch (error) {
    handleSendError(error)
  } finally {
    sending.value = false
  }
}

async function submit(): Promise<void> {
  if (submitting.value) return
  clearError()
  errors.email = validateEmail(email.value)
  errors.code = validateEmailCode(code.value)
  errors.password = validatePassword(password.value)
  errors.agree = agreed.value ? '' : '请先阅读并同意用户协议与隐私政策。'
  if (errors.email || errors.code || errors.password || errors.agree) return

  submitting.value = true
  try {
    await signUp({
      email: email.value.trim(),
      code: code.value.trim(),
      password: password.value,
      ...(nickname.value.trim() ? { nickname: nickname.value.trim() } : {}),
    })
    // 注册响应中的 plan 是精简版，刷新 /auth/me 获取完整套餐后再进入控制台
    await refresh().catch(() => false)
    pushToast({ kind: 'success', title: '注册成功', message: '体验版已开通，开始创建你的第一个应用。' })
    await router.replace({ name: 'overview' })
  } catch (error) {
    showError(error)
    if (isPortalApiError(error) && error.code === PortalErrorCode.EMAIL_CODE_INVALID) {
      errors.code = '验证码错误或已过期，请重新获取。'
    }
    if (isPortalApiError(error) && error.code === PortalErrorCode.EMAIL_TAKEN) {
      errors.email = '该邮箱已注册，请直接登录。'
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AuthCard
    title="创建 CikVerify 账号"
    description="免费开通体验版：1 个应用、SLIDER / ROTATE、每日 5000 次挑战。"
  >
    <div v-if="errorTitle" class="ui-notice ui-notice--danger" role="alert">
      <ShieldAlert :size="18" aria-hidden="true" />
      <div>
        <p class="ui-notice__title">{{ errorTitle }}</p>
        <p class="ui-notice__text">{{ errorMessage }}</p>
        <p v-if="errorHint" class="ui-notice__text">{{ errorHint }}</p>
      </div>
    </div>

    <form class="register__form" novalidate @submit.prevent="submit">
      <div>
        <label for="register-email" class="ui-label">
          邮箱<span class="ui-required" aria-hidden="true">*</span>
        </label>
        <input
          id="register-email"
          v-model="email"
          type="email"
          class="ui-input"
          :class="{ 'ui-input--invalid': errors.email }"
          placeholder="you@example.com"
          autocomplete="email"
          inputmode="email"
          :aria-invalid="errors.email ? 'true' : undefined"
          :aria-describedby="errors.email ? 'register-email-error' : undefined"
          @blur="errors.email = validateEmail(email)"
        />
        <p v-if="errors.email" id="register-email-error" class="ui-field-error">{{ errors.email }}</p>
      </div>

      <div>
        <label for="register-code" class="ui-label">
          邮箱验证码<span class="ui-required" aria-hidden="true">*</span>
        </label>
        <div class="register__code-row">
          <input
            id="register-code"
            ref="codeInput"
            v-model="code"
            type="text"
            class="ui-input mono"
            :class="{ 'ui-input--invalid': errors.code }"
            placeholder="6 位数字"
            autocomplete="one-time-code"
            inputmode="numeric"
            maxlength="6"
            :aria-invalid="errors.code ? 'true' : undefined"
            aria-describedby="register-code-error"
          />
          <button
            type="button"
            class="ui-btn ui-btn--secondary register__send"
            :disabled="sending || remaining > 0"
            @click="sendCode"
          >
            <LoaderCircle v-if="sending" :size="15" class="register__spin" aria-hidden="true" />
            <MailCheck v-else :size="15" aria-hidden="true" />
            {{ sendLabel }}
          </button>
        </div>
        <p v-if="errors.code" id="register-code-error" class="ui-field-error">{{ errors.code }}</p>
        <p v-else class="ui-hint">
          发送前会先弹出线上人机验证，通过后才会发送邮件；验证码 10 分钟内有效。
        </p>
      </div>

      <div>
        <PasswordField
          v-model="password"
          label="设置密码"
          placeholder="8~64 位，至少包含字母和数字"
          autocomplete="new-password"
          required
          :error="errors.password"
        />
        <div v-if="password" class="register__strength" :class="strengthClass">
          <div class="register__strength-bars" aria-hidden="true">
            <span v-for="index in 4" :key="index" :class="{ 'is-on': strength.score >= index }" />
          </div>
          <span class="register__strength-label">密码强度：{{ strength.label }}</span>
        </div>
      </div>

      <div>
        <label for="register-nickname" class="ui-label">昵称（可选）</label>
        <input
          id="register-nickname"
          v-model="nickname"
          type="text"
          class="ui-input"
          placeholder="用于控制台展示，如「小明」"
          autocomplete="nickname"
          maxlength="40"
        />
      </div>

      <div>
        <label class="ui-checkbox register__agree">
          <input v-model="agreed" type="checkbox" />
          <span>
            我已阅读并同意
            <RouterLink :to="{ name: 'terms' }" target="_blank">《用户协议》</RouterLink>
            与
            <RouterLink :to="{ name: 'privacy' }" target="_blank">《隐私政策》</RouterLink>
          </span>
        </label>
        <p v-if="errors.agree" class="ui-field-error">{{ errors.agree }}</p>
      </div>

      <button type="submit" class="ui-btn ui-btn--primary ui-btn--lg ui-btn--block" :disabled="submitting">
        <LoaderCircle v-if="submitting" :size="17" class="register__spin" aria-hidden="true" />
        {{ submitting ? '注册中…' : '注册并进入控制台' }}
        <ArrowRight v-if="!submitting" :size="17" aria-hidden="true" />
      </button>
    </form>

    <p class="register__note">
      注册成功后会自动登录，并创建体验版套餐；appId 由系统生成，appSecret 只在创建应用时展示一次。
    </p>

    <template #footer>
      已有账号？
      <RouterLink :to="{ name: 'login' }">直接登录</RouterLink>
    </template>
  </AuthCard>
</template>

<style scoped>
.register__form {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.register__code-row {
  display: flex;
  gap: var(--space-sm);
}

.register__code-row .ui-input {
  flex: 1;
  min-width: 0;
}

.register__send {
  flex: none;
  min-width: 132px;
  white-space: nowrap;
}

.register__strength {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  margin-top: var(--space-sm);
}

.register__strength-bars {
  display: flex;
  gap: 4px;
}

.register__strength-bars span {
  width: 34px;
  height: 4px;
  border-radius: var(--radius-pill);
  background: var(--color-border);
  transition: background-color var(--duration-fast) var(--ease-standard);
}

.strength--weak .register__strength-bars span.is-on {
  background: var(--color-danger);
}

.strength--fair .register__strength-bars span.is-on {
  background: var(--color-warning);
}

.strength--good .register__strength-bars span.is-on {
  background: var(--brand-500);
}

.strength--strong .register__strength-bars span.is-on {
  background: var(--color-success);
}

.register__strength-label {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.register__agree {
  line-height: 1.7;
}

.register__note {
  color: var(--color-text-subtle);
  font-size: var(--text-xs);
  line-height: 1.7;
  text-align: center;
}

.register__spin {
  animation: register-spin 0.9s linear infinite;
}

@keyframes register-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 480px) {
  .register__code-row {
    flex-direction: column;
  }

  .register__send {
    width: 100%;
  }
}

@media (prefers-reduced-motion: reduce) {
  .register__spin {
    animation: none;
  }
}
</style>
