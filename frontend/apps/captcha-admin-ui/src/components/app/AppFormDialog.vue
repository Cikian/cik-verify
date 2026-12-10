<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { Loader2, ShieldCheck, Ticket, TriangleAlert } from 'lucide-vue-next'
import BaseModal from '@/components/ui/BaseModal.vue'
import { adminApi } from '@/api/admin'
import { toErrorDisplay } from '@/api/errors'
import {
  APP_CAPTCHA_TYPES,
  type AdminApp,
  type AppPayload,
  type CreateAppResult,
} from '@/api/types'
import { captchaTypeLabel } from '@/api/types'
import {
  parseAllowedIps,
  validateAppId,
  validateQuota,
  validateTicketTtl,
} from '@/utils/validation'
import { TICKET_TTL_MAX, TICKET_TTL_MIN } from '@/api/types'

const props = withDefaults(
  defineProps<{
    open: boolean
    mode: 'create' | 'edit'
    app?: AdminApp | null
  }>(),
  { app: null },
)

const emit = defineEmits<{
  close: []
  created: [result: CreateAppResult]
  saved: [app: AdminApp]
}>()

type FieldKey =
  | 'appId'
  | 'allowedTypes'
  | 'defaultType'
  | 'challengePerMinute'
  | 'verifyPerMinute'
  | 'challengePerDay'
  | 'allowedIps'
  | 'ticketTtlSeconds'

const formEl = ref<HTMLFormElement | null>(null)
const appId = ref('')
const enabled = ref(true)
const allowedTypes = ref<string[]>(['SLIDER'])
const defaultType = ref('SLIDER')
const challengePerMinute = ref(60)
const verifyPerMinute = ref(120)
const challengePerDay = ref(20000)
const allowedIpsText = ref('')
const ticketTtlSeconds = ref(120)

const submitting = ref(false)
const errorTitle = ref('')
const errorMessage = ref('')
const errorHint = ref('')

const fieldErrors = reactive<Record<FieldKey, string>>({
  appId: '',
  allowedTypes: '',
  defaultType: '',
  challengePerMinute: '',
  verifyPerMinute: '',
  challengePerDay: '',
  allowedIps: '',
  ticketTtlSeconds: '',
})

const isEdit = computed(() => props.mode === 'edit')
const title = computed(() => (isEdit.value ? '编辑应用' : '新增应用'))
const submitLabel = computed(() => (isEdit.value ? '保存修改' : '创建应用'))
const defaultTypeOptions = computed(() =>
  APP_CAPTCHA_TYPES.filter((type) => allowedTypes.value.includes(type)),
)
const hasFieldErrors = computed(() => Object.values(fieldErrors).some(Boolean))

function clearField(key: FieldKey): void {
  fieldErrors[key] = ''
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''
}

function resetForm(): void {
  const source = props.app
  if (props.mode === 'edit' && source) {
    appId.value = source.appId
    enabled.value = source.enabled
    allowedTypes.value = [...source.allowedTypes]
    defaultType.value = source.defaultType
    challengePerMinute.value = source.quotas.challengePerMinute
    verifyPerMinute.value = source.quotas.verifyPerMinute
    challengePerDay.value = source.quotas.challengePerDay
    allowedIpsText.value = source.allowedIps.join('\n')
    ticketTtlSeconds.value = source.ticketTtlSeconds
  } else {
    appId.value = ''
    enabled.value = true
    allowedTypes.value = ['SLIDER']
    defaultType.value = 'SLIDER'
    challengePerMinute.value = 60
    verifyPerMinute.value = 120
    challengePerDay.value = 20000
    allowedIpsText.value = ''
    ticketTtlSeconds.value = 120
  }
  ;(Object.keys(fieldErrors) as FieldKey[]).forEach((key) => {
    fieldErrors[key] = ''
  })
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''
  submitting.value = false
}

watch(
  () => [props.open, props.mode, props.app?.appId] as const,
  () => {
    if (props.open) resetForm()
  },
  { immediate: true },
)

function toggleType(type: string): void {
  if (allowedTypes.value.includes(type)) {
    allowedTypes.value = allowedTypes.value.filter((item) => item !== type)
    if (defaultType.value === type) {
      defaultType.value = allowedTypes.value[0] ?? ''
    }
  } else {
    allowedTypes.value = [...allowedTypes.value, type]
    if (!defaultType.value) defaultType.value = type
  }
  clearField('allowedTypes')
  clearField('defaultType')
}

async function focusFirstInvalid(): Promise<void> {
  await nextTick()
  formEl.value?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
}

function validate(): boolean {
  ;(Object.keys(fieldErrors) as FieldKey[]).forEach((key) => {
    fieldErrors[key] = ''
  })
  if (!isEdit.value) fieldErrors.appId = validateAppId(appId.value)

  if (allowedTypes.value.length === 0) {
    fieldErrors.allowedTypes = '至少选择一种允许的验证码类型。'
  }
  if (!defaultType.value || !allowedTypes.value.includes(defaultType.value)) {
    fieldErrors.defaultType = '默认类型必须属于已选择的允许类型。'
  }

  fieldErrors.challengePerMinute = validateQuota(Number(challengePerMinute.value), '每分钟挑战配额')
  fieldErrors.verifyPerMinute = validateQuota(Number(verifyPerMinute.value), '每分钟校验配额')
  fieldErrors.challengePerDay = validateQuota(Number(challengePerDay.value), '每日挑战配额')

  const { invalid } = parseAllowedIps(allowedIpsText.value)
  if (invalid.length > 0) {
    fieldErrors.allowedIps = `以下 IP / CIDR 非法：${invalid.join('、')}`
  }

  fieldErrors.ticketTtlSeconds = validateTicketTtl(Number(ticketTtlSeconds.value))

  return !hasFieldErrors.value
}

async function submit(): Promise<void> {
  if (submitting.value) return
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''
  if (!validate()) {
    await focusFirstInvalid()
    return
  }

  const payload: AppPayload = {
    enabled: enabled.value,
    allowedTypes: [...allowedTypes.value],
    defaultType: defaultType.value,
    quotas: {
      challengePerMinute: Number(challengePerMinute.value),
      verifyPerMinute: Number(verifyPerMinute.value),
      challengePerDay: Number(challengePerDay.value),
    },
    allowedIps: parseAllowedIps(allowedIpsText.value).values,
    ticketTtlSeconds: Number(ticketTtlSeconds.value),
  }

  submitting.value = true
  try {
    if (isEdit.value && props.app) {
      const updated = await adminApi.updateApp(props.app.appId, payload)
      emit('saved', updated)
    } else {
      const created = await adminApi.createApp({ appId: appId.value.trim(), ...payload })
      emit('created', created)
    }
  } catch (cause) {
    const display = toErrorDisplay(cause)
    errorTitle.value = display.title
    errorMessage.value = display.message
    errorHint.value = display.hint ?? ''
  } finally {
    submitting.value = false
  }
}

function close(): void {
  if (submitting.value) return
  emit('close')
}
</script>

<template>
  <BaseModal
    :open="open"
    :title="title"
    :description="isEdit ? 'appId 创建后不可修改；保存后立即写入服务端 MySQL 并生效。' : '创建后会自动生成一次性初始 Secret，仅展示一次。'"
    size="lg"
    :closable="!submitting"
    @close="close"
  >
    <form ref="formEl" class="app-form" novalidate @submit.prevent="submit">
      <section class="app-form__section" aria-labelledby="app-form-basic">
        <h3 id="app-form-basic" class="app-form__section-title">基本信息</h3>
        <div class="app-form__grid">
          <div class="app-form__field">
            <label class="ui-label" for="app-form-appid">appId</label>
            <input
              id="app-form-appid"
              v-model="appId"
              class="ui-input mono"
              :class="{ 'ui-input--invalid': fieldErrors.appId }"
              type="text"
              autocomplete="off"
              spellcheck="false"
              maxlength="32"
              placeholder="例如 ck-shop"
              :readonly="isEdit"
              :disabled="submitting"
              :aria-invalid="Boolean(fieldErrors.appId)"
              aria-describedby="app-form-appid-hint"
              @input="clearField('appId')"
            />
            <p id="app-form-appid-hint" class="ui-hint">
              <template v-if="isEdit">appId 创建后不可修改。</template>
              <template v-else>3~32 位，以小写字母或数字开头，仅含小写字母、数字、下划线、短横线。</template>
            </p>
            <p v-if="fieldErrors.appId" class="ui-field-error">{{ fieldErrors.appId }}</p>
          </div>

          <div class="app-form__field">
            <span class="ui-label">启用状态</span>
            <label class="app-form__switch">
              <input
                v-model="enabled"
                type="checkbox"
                class="app-form__switch-input"
                :disabled="submitting"
              />
              <span class="app-form__switch-track" aria-hidden="true"><span class="app-form__switch-thumb" /></span>
              <span>{{ enabled ? '启用应用' : '停用应用' }}</span>
            </label>
            <p class="ui-hint">
              停用后所有使用该应用的业务请求都会被拒绝（HTTP 403 / 业务码 4030）。
            </p>
          </div>
        </div>
      </section>

      <section class="app-form__section" aria-labelledby="app-form-types">
        <h3 id="app-form-types" class="app-form__section-title">验证码类型</h3>
        <fieldset class="app-form__fieldset">
          <legend class="ui-label">允许类型（至少一种）</legend>
          <div class="app-form__types">
            <label
              v-for="type in APP_CAPTCHA_TYPES"
              :key="type"
              class="type-option"
              :class="{ 'type-option--active': allowedTypes.includes(type) }"
            >
              <input
                type="checkbox"
                class="type-option__checkbox"
                :value="type"
                :checked="allowedTypes.includes(type)"
                :disabled="submitting"
                @change="toggleType(type)"
              />
              <span class="type-option__label">{{ captchaTypeLabel(type) }}</span>
              <span class="type-option__code mono">{{ type }}</span>
            </label>
          </div>
          <p v-if="fieldErrors.allowedTypes" class="ui-field-error">{{ fieldErrors.allowedTypes }}</p>
        </fieldset>

        <div class="app-form__field app-form__default-type">
          <label class="ui-label" for="app-form-default-type">默认类型</label>
          <select
            id="app-form-default-type"
            v-model="defaultType"
            class="ui-select"
            :class="{ 'ui-input--invalid': fieldErrors.defaultType }"
            :disabled="submitting || defaultTypeOptions.length === 0"
            :aria-invalid="Boolean(fieldErrors.defaultType)"
            @change="clearField('defaultType')"
          >
            <option v-if="defaultTypeOptions.length === 0" value="">请先选择允许类型</option>
            <option v-for="type in defaultTypeOptions" :key="type" :value="type">
              {{ captchaTypeLabel(type) }}（{{ type }}）
            </option>
          </select>
          <p class="ui-hint">challenge 未指定 type 时使用该默认类型。</p>
          <p v-if="fieldErrors.defaultType" class="ui-field-error">{{ fieldErrors.defaultType }}</p>
        </div>
      </section>

      <section class="app-form__section" aria-labelledby="app-form-quotas">
        <h3 id="app-form-quotas" class="app-form__section-title">配额限制</h3>
        <div class="app-form__grid app-form__grid--three">
          <div class="app-form__field">
            <label class="ui-label" for="app-form-q1">挑战 / 分钟</label>
            <input
              id="app-form-q1"
              v-model.number="challengePerMinute"
              class="ui-input mono"
              :class="{ 'ui-input--invalid': fieldErrors.challengePerMinute }"
              type="number"
              min="1"
              max="10000000"
              step="1"
              :disabled="submitting"
              :aria-invalid="Boolean(fieldErrors.challengePerMinute)"
              @input="clearField('challengePerMinute')"
            />
            <p v-if="fieldErrors.challengePerMinute" class="ui-field-error">
              {{ fieldErrors.challengePerMinute }}
            </p>
          </div>
          <div class="app-form__field">
            <label class="ui-label" for="app-form-q2">校验 / 分钟</label>
            <input
              id="app-form-q2"
              v-model.number="verifyPerMinute"
              class="ui-input mono"
              :class="{ 'ui-input--invalid': fieldErrors.verifyPerMinute }"
              type="number"
              min="1"
              max="10000000"
              step="1"
              :disabled="submitting"
              :aria-invalid="Boolean(fieldErrors.verifyPerMinute)"
              @input="clearField('verifyPerMinute')"
            />
            <p v-if="fieldErrors.verifyPerMinute" class="ui-field-error">
              {{ fieldErrors.verifyPerMinute }}
            </p>
          </div>
          <div class="app-form__field">
            <label class="ui-label" for="app-form-q3">挑战 / 天</label>
            <input
              id="app-form-q3"
              v-model.number="challengePerDay"
              class="ui-input mono"
              :class="{ 'ui-input--invalid': fieldErrors.challengePerDay }"
              type="number"
              min="1"
              max="10000000"
              step="1"
              :disabled="submitting"
              :aria-invalid="Boolean(fieldErrors.challengePerDay)"
              @input="clearField('challengePerDay')"
            />
            <p v-if="fieldErrors.challengePerDay" class="ui-field-error">
              {{ fieldErrors.challengePerDay }}
            </p>
          </div>
        </div>
        <p class="ui-hint">三个配额均为正整数，上限 10,000,000。</p>
      </section>

      <section class="app-form__section" aria-labelledby="app-form-security">
        <h3 id="app-form-security" class="app-form__section-title">接入与安全</h3>
        <div class="app-form__grid">
          <div class="app-form__field">
            <label class="ui-label" for="app-form-ips">允许的 IP / CIDR（可选）</label>
            <textarea
              id="app-form-ips"
              v-model="allowedIpsText"
              class="ui-input app-form__textarea mono"
              :class="{ 'ui-input--invalid': fieldErrors.allowedIps }"
              rows="4"
              placeholder="10.0.0.0/8&#10;203.0.113.10"
              spellcheck="false"
              :disabled="submitting"
              :aria-invalid="Boolean(fieldErrors.allowedIps)"
              @input="clearField('allowedIps')"
            />
            <p class="ui-hint">逗号或换行分隔，支持 IPv4 / IPv6 与 CIDR；留空表示不限制来源 IP。</p>
            <p v-if="fieldErrors.allowedIps" class="ui-field-error">{{ fieldErrors.allowedIps }}</p>
          </div>

          <div class="app-form__field">
            <label class="ui-label" for="app-form-ttl">Ticket TTL（秒）</label>
            <input
              id="app-form-ttl"
              v-model.number="ticketTtlSeconds"
              class="ui-input mono"
              :class="{ 'ui-input--invalid': fieldErrors.ticketTtlSeconds }"
              type="number"
              :min="TICKET_TTL_MIN"
              :max="TICKET_TTL_MAX"
              step="1"
              :disabled="submitting"
              :aria-invalid="Boolean(fieldErrors.ticketTtlSeconds)"
              @input="clearField('ticketTtlSeconds')"
            />
            <p class="ui-hint">允许 {{ TICKET_TTL_MIN }}~{{ TICKET_TTL_MAX }} 秒，下游 ticket 有效期参考该值。</p>
            <p v-if="fieldErrors.ticketTtlSeconds" class="ui-field-error">
              {{ fieldErrors.ticketTtlSeconds }}
            </p>
          </div>
        </div>
        <p class="app-form__secure-note">
          <ShieldCheck :size="14" aria-hidden="true" />
          Secret 由服务端安全生成，仅在创建或轮换时返回一次，管理端不保存明文。
        </p>
      </section>

      <div v-if="errorTitle" class="ui-error-panel" role="alert">
        <TriangleAlert :size="18" aria-hidden="true" />
        <div>
          <p class="ui-error-panel__title">{{ errorTitle }}</p>
          <p class="ui-error-panel__message">{{ errorMessage }}</p>
          <p v-if="errorHint" class="ui-error-panel__hint">{{ errorHint }}</p>
        </div>
      </div>

      <button type="submit" class="sr-only">{{ submitLabel }}</button>
    </form>

    <template #footer>
      <button
        type="button"
        class="ui-btn ui-btn--outline"
        :disabled="submitting"
        @click="close"
      >
        取消
      </button>
      <button type="button" class="ui-btn ui-btn--primary" :disabled="submitting" @click="submit">
        <Loader2 v-if="submitting" :size="15" class="spin" aria-hidden="true" />
        <Ticket v-else :size="15" aria-hidden="true" />
        {{ submitting ? '保存中…' : submitLabel }}
      </button>
    </template>
  </BaseModal>
</template>

<style scoped>
.app-form {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
}

.app-form__section {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
  padding-bottom: var(--space-md);
  border-bottom: 1px solid var(--color-border);
}

.app-form__section:last-of-type {
  border-bottom: none;
  padding-bottom: 0;
}

.app-form__section-title {
  font-size: var(--text-sm);
  color: var(--color-muted-foreground);
  letter-spacing: 0.04em;
  text-transform: uppercase;
}

.app-form__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-md);
}

.app-form__grid--three {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.app-form__field {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.app-form__fieldset {
  margin: 0;
  padding: 0;
  border: none;
  min-width: 0;
}

.app-form__types {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-sm);
}

.type-option {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  padding: var(--space-sm) var(--space-md);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-card-solid);
  cursor: pointer;
  transition: border-color var(--duration-fast) var(--ease-standard),
    background-color var(--duration-fast) var(--ease-standard);
}

.type-option:hover {
  border-color: var(--color-border-strong);
}

.type-option--active {
  border-color: var(--status-up-border);
  background: var(--status-up-bg);
}

.type-option__checkbox {
  width: 16px;
  height: 16px;
  flex: none;
  accent-color: var(--color-accent-strong);
  cursor: pointer;
}

.type-option__label {
  font-size: var(--text-sm);
  font-weight: 500;
}

.type-option__code {
  margin-left: auto;
  color: var(--color-muted-foreground);
  font-size: 11px;
}

.app-form__default-type {
  max-width: 320px;
}

.app-form__switch {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: var(--space-sm);
  cursor: pointer;
  font-size: var(--text-sm);
  min-height: 40px;
}

.app-form__switch-input {
  position: absolute;
  opacity: 0;
  width: 1px;
  height: 1px;
}

.app-form__switch-track {
  position: relative;
  width: 40px;
  height: 22px;
  border-radius: var(--radius-pill);
  background: var(--color-border-strong);
  transition: background-color var(--duration-fast) var(--ease-standard);
  flex: none;
}

.app-form__switch-thumb {
  position: absolute;
  top: 3px;
  left: 3px;
  width: 16px;
  height: 16px;
  border-radius: 50%;
  background: #ffffff;
  box-shadow: var(--shadow-sm);
  transition: transform var(--duration-fast) var(--ease-standard);
}

.app-form__switch-input:checked + .app-form__switch-track {
  background: var(--color-accent-strong);
}

.app-form__switch-input:checked + .app-form__switch-track .app-form__switch-thumb {
  transform: translateX(18px);
}

.app-form__switch-input:focus-visible + .app-form__switch-track {
  outline: 2px solid var(--color-ring);
  outline-offset: 2px;
}

.app-form__textarea {
  resize: vertical;
  min-height: 96px;
  line-height: 1.6;
}

.app-form__secure-note {
  display: inline-flex;
  align-items: center;
  gap: 6px;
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

@media (max-width: 640px) {
  .app-form__grid,
  .app-form__grid--three,
  .app-form__types {
    grid-template-columns: minmax(0, 1fr);
  }

  .app-form__default-type {
    max-width: none;
  }
}
</style>
