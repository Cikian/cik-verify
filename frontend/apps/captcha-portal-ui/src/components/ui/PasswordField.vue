<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import { Eye, EyeOff } from 'lucide-vue-next'

const props = withDefaults(
  defineProps<{
    modelValue: string
    label?: string
    placeholder?: string
    autocomplete?: string
    error?: string
    hint?: string
    disabled?: boolean
    required?: boolean
    id?: string
  }>(),
  {
    label: '',
    placeholder: '',
    autocomplete: 'current-password',
    error: '',
    hint: '',
    disabled: false,
    required: false,
    id: '',
  },
)

const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

const uid = useId()
const fieldId = computed(() => props.id || `password-${uid}`)
const visible = ref(false)
const inputType = computed(() => (visible.value ? 'text' : 'password'))
const describedBy = computed(() => {
  if (props.error) return `${fieldId.value}-error`
  if (props.hint) return `${fieldId.value}-hint`
  return undefined
})

function onInput(event: Event): void {
  emit('update:modelValue', (event.target as HTMLInputElement).value)
}
</script>

<template>
  <div class="password-field">
    <label v-if="label" :for="fieldId" class="ui-label">
      {{ label }}<span v-if="required" class="ui-required" aria-hidden="true">*</span>
    </label>
    <div class="password-field__control">
      <input
        :id="fieldId"
        :type="inputType"
        :value="modelValue"
        :placeholder="placeholder"
        :autocomplete="autocomplete"
        :disabled="disabled"
        :required="required"
        class="ui-input password-field__input"
        :class="{ 'ui-input--invalid': error }"
        :aria-invalid="error ? 'true' : undefined"
        :aria-describedby="describedBy"
        @input="onInput"
      />
      <button
        type="button"
        class="password-field__toggle"
        :aria-label="visible ? '隐藏密码' : '显示密码'"
        :aria-pressed="visible"
        tabindex="0"
        @click="visible = !visible"
      >
        <EyeOff v-if="visible" :size="17" aria-hidden="true" />
        <Eye v-else :size="17" aria-hidden="true" />
      </button>
    </div>
    <p v-if="error" :id="`${fieldId}-error`" class="ui-field-error">{{ error }}</p>
    <p v-else-if="hint" :id="`${fieldId}-hint`" class="ui-hint">{{ hint }}</p>
  </div>
</template>

<style scoped>
.password-field {
  width: 100%;
}

.password-field__control {
  position: relative;
}

.password-field__input {
  padding-right: 46px;
}

.password-field__toggle {
  position: absolute;
  top: 50%;
  right: 6px;
  transform: translateY(-50%);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border: none;
  border-radius: var(--radius-xs);
  background: transparent;
  color: var(--color-text-muted);
  cursor: pointer;
  transition:
    background-color var(--duration-fast) var(--ease-standard),
    color var(--duration-fast) var(--ease-standard);
}

.password-field__toggle:hover {
  background: var(--color-bg-soft);
  color: var(--color-text);
}
</style>
