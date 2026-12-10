<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { ArrowRight, CheckCircle2, LoaderCircle, MailCheck, ShieldAlert } from 'lucide-vue-next'
import AuthCard from '@/components/ui/AuthCard.vue'
import PasswordField from '@/components/ui/PasswordField.vue'
import { PortalErrorCode, isPortalApiError, toErrorDisplay } from '@/api/errors'
import { resetPassword, sendEmailCode } from '@/api/portal'
import type { EmailCodeData } from '@/api/types'
import { useCountdown } from '@/composables/useCountdown'
import { CaptchaCancelledError, CaptchaOpenError, openCaptcha } from '@/services/captcha'
import { pushToast } from '@/stores/toast'
import { validateEmail, validateEmailCode, validatePassword } from '@/utils/validation'

const email = ref('')
const code = ref('')
const password = ref('')

const errors = reactive({ email: '', code: '', password: '' })
const sending = ref(false)
const submitting = ref(false)
const sent = ref(false)
const done = ref(false)
const errorTitle = ref('')
const errorMessage = ref('')
const errorHint = ref('')

const { remaining, start: startCountdown } = useCountdown()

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
  // 防邮箱枚举：无论邮箱是否存在都提示成功
  pushToast({
    kind: 'success',
    title: '验证码已发送',
    message: '如果该邮箱已注册，你会在几分钟内收到验证码，请查收。',
  })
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
        purpose: 'RESET_PASSWORD',
        captchaTicket: ticket,
      })
    } catch (error) {
      if (isPortalApiError(error) && error.code === PortalErrorCode.CAPTCHA_TICKET_INVALID) {
        const retryTicket = await requestTicket()
        if (!retryTicket) return
        data = await sendEmailCode({
          email: email.value.trim(),
          purpose: 'RESET_PASSWORD',
          captchaTicket: retryTicket,
        })
      } else {
        throw error
      }
    }
    handleCodeSent(data)
  } catch (error) {
    if (isPortalApiError(error) && error.code === PortalErrorCode.RATE_LIMITED) {
      const wait = error.retryAfterSeconds ?? 60
      startCountdown(wait)
      errorTitle.value = '发送过于频繁'
      errorMessage.value = `请在 ${wait} 秒后重试。`
    } else {
      showError(error)
    }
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
  if (errors.email || errors.code || errors.password) return

  submitting.value = true
  try {
    await resetPassword({
      email: email.value.trim(),
      code: code.value.trim(),
      password: password.value,
    })
    done.value = true
    pushToast({ kind: 'success', title: '密码已重置', message: '该账号的全部会话已失效，请使用新密码登录。' })
  } catch (error) {
    showError(error)
    if (isPortalApiError(error) && error.code === PortalErrorCode.EMAIL_CODE_INVALID) {
      errors.code = '验证码错误或已过期，请重新获取。'
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AuthCard
    title="找回密码"
    description="通过注册邮箱验证身份并设置新密码，重置后所有设备将退出登录。"
  >
    <div v-if="done" class="forgot__done">
      <div class="ui-notice ui-notice--success" role="status">
        <CheckCircle2 :size="18" aria-hidden="true" />
        <div>
          <p class="ui-notice__title">密码已重置</p>
          <p class="ui-notice__text">请使用新密码登录；此前登录的所有设备会话已失效。</p>
        </div>
      </div>
      <RouterLink :to="{ name: 'login' }" class="ui-btn ui-btn--primary ui-btn--lg ui-btn--block">
        去登录
        <ArrowRight :size="17" aria-hidden="true" />
      </RouterLink>
    </div>

    <template v-else>
      <div v-if="errorTitle" class="ui-notice ui-notice--danger" role="alert">
        <ShieldAlert :size="18" aria-hidden="true" />
        <div>
          <p class="ui-notice__title">{{ errorTitle }}</p>
          <p class="ui-notice__text">{{ errorMessage }}</p>
          <p v-if="errorHint" class="ui-notice__text">{{ errorHint }}</p>
        </div>
      </div>

      <form class="forgot__form" novalidate @submit.prevent="submit">
        <div>
          <label for="forgot-email" class="ui-label">
            注册邮箱<span class="ui-required" aria-hidden="true">*</span>
          </label>
          <input
            id="forgot-email"
            v-model="email"
            type="email"
            class="ui-input"
            :class="{ 'ui-input--invalid': errors.email }"
            placeholder="you@example.com"
            autocomplete="email"
            inputmode="email"
            :aria-invalid="errors.email ? 'true' : undefined"
            @blur="errors.email = validateEmail(email)"
          />
          <p v-if="errors.email" class="ui-field-error">{{ errors.email }}</p>
        </div>

        <div>
          <label for="forgot-code" class="ui-label">
            邮箱验证码<span class="ui-required" aria-hidden="true">*</span>
          </label>
          <div class="forgot__code-row">
            <input
              id="forgot-code"
              v-model="code"
              type="text"
              class="ui-input mono"
              :class="{ 'ui-input--invalid': errors.code }"
              placeholder="6 位数字"
              autocomplete="one-time-code"
              inputmode="numeric"
              maxlength="6"
              :aria-invalid="errors.code ? 'true' : undefined"
            />
            <button
              type="button"
              class="ui-btn ui-btn--secondary forgot__send"
              :disabled="sending || remaining > 0"
              @click="sendCode"
            >
              <LoaderCircle v-if="sending" :size="15" class="forgot__spin" aria-hidden="true" />
              <MailCheck v-else :size="15" aria-hidden="true" />
              {{ sendLabel }}
            </button>
          </div>
          <p v-if="errors.code" class="ui-field-error">{{ errors.code }}</p>
          <p v-else class="ui-hint">发送前需要先完成线上人机验证；验证码 10 分钟内有效。</p>
        </div>

        <PasswordField
          v-model="password"
          label="新密码"
          placeholder="8~64 位，至少包含字母和数字"
          autocomplete="new-password"
          required
          :error="errors.password"
        />

        <button type="submit" class="ui-btn ui-btn--primary ui-btn--lg ui-btn--block" :disabled="submitting">
          <LoaderCircle v-if="submitting" :size="17" class="forgot__spin" aria-hidden="true" />
          {{ submitting ? '提交中…' : '重置密码' }}
          <ArrowRight v-if="!submitting" :size="17" aria-hidden="true" />
        </button>
      </form>

      <p class="forgot__hint">重置后该账号的所有会话都会被删除，需要重新登录。</p>
    </template>

    <template #footer>
      {{ done ? '' : '想起密码了？' }}
      <RouterLink :to="{ name: 'login' }">返回登录</RouterLink>
    </template>
  </AuthCard>
</template>

<style scoped>
.forgot__form {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.forgot__code-row {
  display: flex;
  gap: var(--space-sm);
}

.forgot__code-row .ui-input {
  flex: 1;
  min-width: 0;
}

.forgot__send {
  flex: none;
  min-width: 132px;
  white-space: nowrap;
}

.forgot__done {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
}

.forgot__hint {
  color: var(--color-text-subtle);
  font-size: var(--text-xs);
  line-height: 1.7;
  text-align: center;
}

.forgot__spin {
  animation: forgot-spin 0.9s linear infinite;
}

@keyframes forgot-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 480px) {
  .forgot__code-row {
    flex-direction: column;
  }

  .forgot__send {
    width: 100%;
  }
}

@media (prefers-reduced-motion: reduce) {
  .forgot__spin {
    animation: none;
  }
}
</style>
