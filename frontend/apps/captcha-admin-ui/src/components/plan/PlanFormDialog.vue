<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { Loader2, Save, ShieldCheck, TriangleAlert } from 'lucide-vue-next'
import BaseModal from '@/components/ui/BaseModal.vue'
import { adminApi } from '@/api/admin'
import { toErrorDisplay } from '@/api/errors'
import {
  APP_CAPTCHA_TYPES,
  PLAN_CODE_PATTERN,
  PLAN_MAX_APPS_MAX,
  PLAN_MAX_APPS_MIN,
  TICKET_TTL_MAX,
  TICKET_TTL_MIN,
  captchaTypeLabel,
  type Plan,
  type PlanPayload,
  type PlanUpdateResult,
} from '@/api/types'
import { validateQuota, validateTicketTtl } from '@/utils/validation'

const props = withDefaults(
  defineProps<{
    open: boolean
    mode: 'create' | 'edit'
    plan?: Plan | null
  }>(),
  { plan: null },
)

const emit = defineEmits<{
  close: []
  saved: [result: PlanUpdateResult]
}>()

type FieldKey =
  | 'code'
  | 'name'
  | 'description'
  | 'maxApps'
  | 'allowedTypes'
  | 'challengePerMinute'
  | 'verifyPerMinute'
  | 'challengePerDay'
  | 'ticketTtlSeconds'
  | 'sortOrder'

const formEl = ref<HTMLFormElement | null>(null)
const code = ref('')
const name = ref('')
const description = ref('')
const maxApps = ref(1)
const allowedTypes = ref<string[]>(['SLIDER'])
const challengePerMinute = ref(60)
const verifyPerMinute = ref(120)
const challengePerDay = ref(20000)
const ticketTtlSeconds = ref(120)
const enabled = ref(true)
const sortOrder = ref(10)

const submitting = ref(false)
const errorTitle = ref('')
const errorMessage = ref('')
const errorHint = ref('')

const fieldErrors = reactive<Record<FieldKey, string>>({
  code: '',
  name: '',
  description: '',
  maxApps: '',
  allowedTypes: '',
  challengePerMinute: '',
  verifyPerMinute: '',
  challengePerDay: '',
  ticketTtlSeconds: '',
  sortOrder: '',
})

const isEdit = computed(() => props.mode === 'edit')
const title = computed(() => (isEdit.value ? '编辑套餐' : '新增套餐'))
const submitLabel = computed(() => (isEdit.value ? '保存修改' : '创建套餐'))
const hasFieldErrors = computed(() => Object.values(fieldErrors).some(Boolean))

function clearField(key: FieldKey): void {
  fieldErrors[key] = ''
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''
}

function resetForm(): void {
  const source = props.plan
  if (props.mode === 'edit' && source) {
    code.value = source.code
    name.value = source.name
    description.value = source.description ?? ''
    maxApps.value = source.maxApps
    allowedTypes.value = [...source.allowedTypes]
    challengePerMinute.value = source.quotas.challengePerMinute
    verifyPerMinute.value = source.quotas.verifyPerMinute
    challengePerDay.value = source.quotas.challengePerDay
    ticketTtlSeconds.value = source.ticketTtlSeconds
    enabled.value = source.enabled
    sortOrder.value = source.sortOrder
  } else {
    code.value = ''
    name.value = ''
    description.value = ''
    maxApps.value = 1
    allowedTypes.value = ['SLIDER']
    challengePerMinute.value = 60
    verifyPerMinute.value = 120
    challengePerDay.value = 20000
    ticketTtlSeconds.value = 120
    enabled.value = true
    sortOrder.value = 10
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
  () => [props.open, props.mode, props.plan?.code] as const,
  () => {
    if (props.open) resetForm()
  },
  { immediate: true },
)

function onCodeInput(event: Event): void {
  const input = event.target as HTMLInputElement
  const next = input.value.toUpperCase()
  code.value = next
  if (input.value !== next) input.value = next
  clearField('code')
}

function toggleType(type: string): void {
  if (allowedTypes.value.includes(type)) {
    allowedTypes.value = allowedTypes.value.filter((item) => item !== type)
  } else {
    allowedTypes.value = [...allowedTypes.value, type]
  }
  clearField('allowedTypes')
}

async function focusFirstInvalid(): Promise<void> {
  await nextTick()
  formEl.value?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
}

function validate(): boolean {
  ;(Object.keys(fieldErrors) as FieldKey[]).forEach((key) => {
    fieldErrors[key] = ''
  })

  if (!isEdit.value) {
    const trimmed = code.value.trim()
    if (!trimmed) {
      fieldErrors.code = '请输入套餐编码。'
    } else if (!PLAN_CODE_PATTERN.test(trimmed)) {
      fieldErrors.code = '编码需以大写字母开头，3~32 位，只能包含大写字母、数字和下划线。'
    }
  }

  const trimmedName = name.value.trim()
  if (!trimmedName) fieldErrors.name = '请输入套餐名称。'
  else if (trimmedName.length > 64) fieldErrors.name = '套餐名称不能超过 64 个字符。'

  if (description.value.length > 255) fieldErrors.description = '套餐描述不能超过 255 个字符。'

  if (!Number.isInteger(Number(maxApps.value))) {
    fieldErrors.maxApps = 'maxApps 必须为整数。'
  } else if (Number(maxApps.value) < PLAN_MAX_APPS_MIN || Number(maxApps.value) > PLAN_MAX_APPS_MAX) {
    fieldErrors.maxApps = `maxApps 必须在 ${PLAN_MAX_APPS_MIN}~${PLAN_MAX_APPS_MAX} 之间。`
  }

  if (allowedTypes.value.length === 0) fieldErrors.allowedTypes = '至少选择一种允许的验证码类型。'

  fieldErrors.challengePerMinute = validateQuota(Number(challengePerMinute.value), '每分钟挑战配额')
  fieldErrors.verifyPerMinute = validateQuota(Number(verifyPerMinute.value), '每分钟校验配额')
  fieldErrors.challengePerDay = validateQuota(Number(challengePerDay.value), '每日挑战配额')
  fieldErrors.ticketTtlSeconds = validateTicketTtl(Number(ticketTtlSeconds.value))

  const order = Number(sortOrder.value)
  if (!Number.isInteger(order) || order < 0 || order > 1_000_000) {
    fieldErrors.sortOrder = '排序值必须为 0~1000000 的整数。'
  }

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

  const payload: PlanPayload = {
    name: name.value.trim(),
    description: description.value.trim() || null,
    maxApps: Number(maxApps.value),
    allowedTypes: [...allowedTypes.value],
    quotas: {
      challengePerMinute: Number(challengePerMinute.value),
      verifyPerMinute: Number(verifyPerMinute.value),
      challengePerDay: Number(challengePerDay.value),
    },
    ticketTtlSeconds: Number(ticketTtlSeconds.value),
    enabled: enabled.value,
    sortOrder: Number(sortOrder.value),
  }

  submitting.value = true
  try {
    if (isEdit.value && props.plan) {
      const result = await adminApi.updatePlan(props.plan.code, payload)
      emit('saved', result)
    } else {
      const created = await adminApi.createPlan({ code: code.value.trim().toUpperCase(), ...payload })
      emit('saved', { plan: created, syncedApps: 0 })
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
    :description="
      isEdit
        ? `保存后会把使用该套餐的用户自助应用同步为新配置（当前影响 ${plan?.appCount ?? 0} 个应用）。`
        : '创建后即可在客户门户注册 / 申请时使用；套餐编码创建后不可修改。'
    "
    size="lg"
    :closable="!submitting"
    @close="close"
  >
    <form ref="formEl" class="plan-form" novalidate @submit.prevent="submit">
      <section class="plan-form__section" aria-labelledby="plan-form-basic">
        <h3 id="plan-form-basic" class="plan-form__section-title">基本信息</h3>
        <div class="plan-form__grid">
          <div class="plan-form__field">
            <label class="ui-label" for="plan-form-code">套餐编码</label>
            <input
              id="plan-form-code"
              v-model="code"
              class="ui-input mono"
              :class="{ 'ui-input--invalid': fieldErrors.code }"
              type="text"
              autocomplete="off"
              spellcheck="false"
              maxlength="32"
              placeholder="例如 STARTER"
              :readonly="isEdit"
              :disabled="submitting"
              :aria-invalid="Boolean(fieldErrors.code)"
              aria-describedby="plan-form-code-hint"
              @input="onCodeInput"
            />
            <p id="plan-form-code-hint" class="ui-hint">
              <template v-if="isEdit">套餐编码创建后不可修改。</template>
              <template v-else>大写字母开头，3~32 位，仅含大写字母、数字、下划线。</template>
            </p>
            <p v-if="fieldErrors.code" class="ui-field-error">{{ fieldErrors.code }}</p>
          </div>

          <div class="plan-form__field">
            <label class="ui-label" for="plan-form-name">套餐名称</label>
            <input
              id="plan-form-name"
              v-model="name"
              class="ui-input"
              :class="{ 'ui-input--invalid': fieldErrors.name }"
              type="text"
              maxlength="64"
              placeholder="例如 专业版"
              :disabled="submitting"
              :aria-invalid="Boolean(fieldErrors.name)"
              @input="clearField('name')"
            />
            <p v-if="fieldErrors.name" class="ui-field-error">{{ fieldErrors.name }}</p>
          </div>

          <div class="plan-form__field plan-form__field--wide">
            <label class="ui-label" for="plan-form-desc">套餐描述</label>
            <textarea
              id="plan-form-desc"
              v-model="description"
              class="ui-input plan-form__textarea"
              :class="{ 'ui-input--invalid': fieldErrors.description }"
              rows="2"
              maxlength="255"
              placeholder="展示在客户门户套餐页上的说明"
              :disabled="submitting"
              :aria-invalid="Boolean(fieldErrors.description)"
              @input="clearField('description')"
            />
            <p v-if="fieldErrors.description" class="ui-field-error">{{ fieldErrors.description }}</p>
          </div>

          <div class="plan-form__field">
            <span class="ui-label">启用状态</span>
            <label class="plan-form__switch">
              <input v-model="enabled" type="checkbox" class="plan-form__switch-input" :disabled="submitting" />
              <span class="plan-form__switch-track" aria-hidden="true"><span class="plan-form__switch-thumb" /></span>
              <span>{{ enabled ? '套餐可购买 / 使用' : '套餐已停用' }}</span>
            </label>
            <p class="ui-hint">内置体验版（TRIAL）不允许停用；停用后不影响已创建应用的运行。</p>
          </div>

          <div class="plan-form__field">
            <label class="ui-label" for="plan-form-sort">排序值</label>
            <input
              id="plan-form-sort"
              v-model.number="sortOrder"
              class="ui-input mono"
              :class="{ 'ui-input--invalid': fieldErrors.sortOrder }"
              type="number"
              min="0"
              max="1000000"
              step="1"
              :disabled="submitting"
              :aria-invalid="Boolean(fieldErrors.sortOrder)"
              @input="clearField('sortOrder')"
            />
            <p class="ui-hint">数值越小越靠前，用于控制门户套餐列表顺序。</p>
            <p v-if="fieldErrors.sortOrder" class="ui-field-error">{{ fieldErrors.sortOrder }}</p>
          </div>
        </div>
      </section>

      <section class="plan-form__section" aria-labelledby="plan-form-types">
        <h3 id="plan-form-types" class="plan-form__section-title">应用数量与验证码类型</h3>
        <div class="plan-form__field plan-form__maxapps">
          <label class="ui-label" for="plan-form-maxapps">可创建应用数（maxApps）</label>
          <input
            id="plan-form-maxapps"
            v-model.number="maxApps"
            class="ui-input mono"
            :class="{ 'ui-input--invalid': fieldErrors.maxApps }"
            type="number"
            :min="PLAN_MAX_APPS_MIN"
            :max="PLAN_MAX_APPS_MAX"
            step="1"
            :disabled="submitting"
            :aria-invalid="Boolean(fieldErrors.maxApps)"
            @input="clearField('maxApps')"
          />
          <p class="ui-hint">允许 {{ PLAN_MAX_APPS_MIN }}~{{ PLAN_MAX_APPS_MAX }} 个应用。</p>
          <p v-if="fieldErrors.maxApps" class="ui-field-error">{{ fieldErrors.maxApps }}</p>
        </div>

        <fieldset class="plan-form__fieldset">
          <legend class="ui-label">允许类型（至少一种）</legend>
          <div class="plan-form__types">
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
      </section>

      <section class="plan-form__section" aria-labelledby="plan-form-quotas">
        <h3 id="plan-form-quotas" class="plan-form__section-title">配额与 Ticket TTL</h3>
        <div class="plan-form__grid plan-form__grid--three">
          <div class="plan-form__field">
            <label class="ui-label" for="plan-form-q1">挑战 / 分钟</label>
            <input
              id="plan-form-q1"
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
            <p v-if="fieldErrors.challengePerMinute" class="ui-field-error">{{ fieldErrors.challengePerMinute }}</p>
          </div>
          <div class="plan-form__field">
            <label class="ui-label" for="plan-form-q2">校验 / 分钟</label>
            <input
              id="plan-form-q2"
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
            <p v-if="fieldErrors.verifyPerMinute" class="ui-field-error">{{ fieldErrors.verifyPerMinute }}</p>
          </div>
          <div class="plan-form__field">
            <label class="ui-label" for="plan-form-q3">挑战 / 天</label>
            <input
              id="plan-form-q3"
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
            <p v-if="fieldErrors.challengePerDay" class="ui-field-error">{{ fieldErrors.challengePerDay }}</p>
          </div>
        </div>
        <div class="plan-form__field plan-form__ttl">
          <label class="ui-label" for="plan-form-ttl">Ticket TTL（秒）</label>
          <input
            id="plan-form-ttl"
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
          <p class="ui-hint">允许 {{ TICKET_TTL_MIN }}~{{ TICKET_TTL_MAX }} 秒；该套餐下应用创建 ticket 时使用。</p>
          <p v-if="fieldErrors.ticketTtlSeconds" class="ui-field-error">{{ fieldErrors.ticketTtlSeconds }}</p>
        </div>
      </section>

      <div v-if="errorTitle" class="ui-error-panel" role="alert">
        <TriangleAlert :size="18" aria-hidden="true" />
        <div>
          <p class="ui-error-panel__title">{{ errorTitle }}</p>
          <p class="ui-error-panel__message">{{ errorMessage }}</p>
          <p v-if="errorHint" class="ui-error-panel__hint">{{ errorHint }}</p>
        </div>
      </div>

      <p class="plan-form__note">
        <ShieldCheck :size="14" aria-hidden="true" />
        保存后服务端会把该套餐下用户的自助应用同步为新配额 / 类型；返回的 syncedApps 会提示同步应用数量。
      </p>

      <button type="submit" class="sr-only">{{ submitLabel }}</button>
    </form>

    <template #footer>
      <button type="button" class="ui-btn ui-btn--outline" :disabled="submitting" @click="close">取消</button>
      <button type="button" class="ui-btn ui-btn--primary" :disabled="submitting" @click="submit">
        <Loader2 v-if="submitting" :size="15" class="spin" aria-hidden="true" />
        <Save v-else :size="15" aria-hidden="true" />
        {{ submitting ? '保存中…' : submitLabel }}
      </button>
    </template>
  </BaseModal>
</template>

<style scoped>
.plan-form {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
}

.plan-form__section {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
  padding-bottom: var(--space-md);
  border-bottom: 1px solid var(--color-border);
}

.plan-form__section:last-of-type {
  border-bottom: none;
  padding-bottom: 0;
}

.plan-form__section-title {
  font-size: var(--text-sm);
  color: var(--color-muted-foreground);
  letter-spacing: 0.04em;
  text-transform: uppercase;
}

.plan-form__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-md);
}

.plan-form__grid--three {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.plan-form__field {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.plan-form__field--wide {
  grid-column: 1 / -1;
}

.plan-form__fieldset {
  margin: 0;
  padding: 0;
  border: none;
  min-width: 0;
}

.plan-form__types {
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

.plan-form__maxapps,
.plan-form__ttl {
  max-width: 320px;
}

.plan-form__textarea {
  resize: vertical;
  min-height: 64px;
  line-height: 1.6;
}

.plan-form__switch {
  display: inline-flex;
  align-items: center;
  gap: var(--space-sm);
  cursor: pointer;
  font-size: var(--text-sm);
  min-height: 40px;
}

.plan-form__switch-input {
  position: absolute;
  opacity: 0;
  width: 1px;
  height: 1px;
}

.plan-form__switch-track {
  position: relative;
  width: 40px;
  height: 22px;
  border-radius: var(--radius-pill);
  background: var(--color-border-strong);
  transition: background-color var(--duration-fast) var(--ease-standard);
  flex: none;
}

.plan-form__switch-thumb {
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

.plan-form__switch-input:checked + .plan-form__switch-track {
  background: var(--color-accent-strong);
}

.plan-form__switch-input:checked + .plan-form__switch-track .plan-form__switch-thumb {
  transform: translateX(18px);
}

.plan-form__switch-input:focus-visible + .plan-form__switch-track {
  outline: 2px solid var(--color-ring);
  outline-offset: 2px;
}

.plan-form__note {
  display: inline-flex;
  align-items: flex-start;
  gap: 6px;
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.plan-form__note svg {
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
  .plan-form__grid,
  .plan-form__grid--three,
  .plan-form__types {
    grid-template-columns: minmax(0, 1fr);
  }

  .plan-form__maxapps,
  .plan-form__ttl {
    max-width: none;
  }
}
</style>
