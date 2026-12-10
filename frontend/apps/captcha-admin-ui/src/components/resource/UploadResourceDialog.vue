<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import {
  Cloud,
  FileImage,
  HardDrive,
  Loader2,
  TriangleAlert,
  UploadCloud,
  X,
} from 'lucide-vue-next'
import BaseModal from '@/components/ui/BaseModal.vue'
import { adminApi } from '@/api/admin'
import { toErrorDisplay } from '@/api/errors'
import {
  RESOURCE_CAPTCHA_TYPES,
  RESOURCE_MAX_UPLOAD_BYTES,
  UPLOAD_STORAGE_OPTIONS,
  captchaTypeLabel,
  type ResourceItem,
  type ResourceStorageType,
} from '@/api/types'
import { formatBytes } from '@/utils/format'

const props = withDefaults(
  defineProps<{
    open: boolean
    defaultCaptchaType?: string
  }>(),
  { defaultCaptchaType: 'ALL' },
)

const emit = defineEmits<{ close: []; uploaded: [resource: ResourceItem] }>()

const fileInput = ref<HTMLInputElement | null>(null)
const file = ref<File | null>(null)
const previewUrl = ref('')
const dragging = ref(false)
const captchaType = ref<string>('ALL')
const storageType = ref<Extract<ResourceStorageType, 'LOCAL' | 'OSS'>>('LOCAL')
const tag = ref('default')
const submitting = ref(false)
const fileError = ref('')
const errorTitle = ref('')
const errorMessage = ref('')
const errorHint = ref('')

const canClose = computed(() => !submitting.value)

const ACCEPTED_TYPES = ['image/jpeg', 'image/png']

function revokePreview(): void {
  if (previewUrl.value) {
    URL.revokeObjectURL(previewUrl.value)
    previewUrl.value = ''
  }
}

function resetForm(): void {
  revokePreview()
  file.value = null
  if (fileInput.value) fileInput.value.value = ''
  captchaType.value = (RESOURCE_CAPTCHA_TYPES as readonly string[]).includes(props.defaultCaptchaType)
    ? props.defaultCaptchaType
    : 'ALL'
  storageType.value = 'LOCAL'
  tag.value = 'default'
  submitting.value = false
  fileError.value = ''
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''
  dragging.value = false
}

watch(
  () => props.open,
  (open) => {
    if (open) resetForm()
    else revokePreview()
  },
)

onBeforeUnmount(revokePreview)

function validationMessage(candidate: File): string {
  const typeOk = ACCEPTED_TYPES.includes(candidate.type)
  const extOk = /\.(jpe?g|png)$/i.test(candidate.name)
  if (!typeOk && !extOk) return '仅支持 JPG / PNG 格式的图片。'
  if (candidate.size === 0) return '文件为空，请重新选择。'
  if (candidate.size > RESOURCE_MAX_UPLOAD_BYTES) {
    return `图片大小 ${formatBytes(candidate.size)} 超过上限 5MB，请压缩后再上传。`
  }
  return ''
}

function acceptFile(candidate: File | null | undefined): void {
  if (!candidate) return
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''
  const message = validationMessage(candidate)
  if (message) {
    fileError.value = message
    return
  }
  fileError.value = ''
  revokePreview()
  file.value = candidate
  previewUrl.value = URL.createObjectURL(candidate)
}

function onFileChange(event: Event): void {
  const input = event.target as HTMLInputElement
  acceptFile(input.files?.[0])
  // 允许重复选择同一文件时也触发 change
  input.value = ''
}

function onDrop(event: DragEvent): void {
  dragging.value = false
  acceptFile(event.dataTransfer?.files?.[0])
}

function clearFile(): void {
  revokePreview()
  file.value = null
  fileError.value = ''
  if (fileInput.value) fileInput.value.value = ''
}

function close(): void {
  if (!canClose.value) return
  emit('close')
}

async function submit(): Promise<void> {
  if (submitting.value) return
  fileError.value = ''
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''

  if (!file.value) {
    fileError.value = '请选择要上传的 JPG / PNG 图片。'
    return
  }
  const message = validationMessage(file.value)
  if (message) {
    fileError.value = message
    return
  }
  const trimmedTag = tag.value.trim()
  if (trimmedTag.length > 64) {
    errorTitle.value = '标签过长'
    errorMessage.value = '标签长度不能超过 64 个字符。'
    return
  }

  submitting.value = true
  try {
    const uploaded = await adminApi.uploadResource({
      file: file.value,
      captchaType: captchaType.value,
      storageType: storageType.value,
      tag: trimmedTag || 'default',
    })
    emit('uploaded', uploaded)
    emit('close')
  } catch (cause) {
    const display = toErrorDisplay(cause)
    errorTitle.value = display.title
    errorMessage.value = display.message
    errorHint.value = display.hint ?? ''
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <BaseModal
    :open="open"
    title="上传验证码背景图"
    description="图片由验证码服务统一保存与下发；选择「全部（通用）」时，服务端 reload 后会注入四个图片类型池。"
    size="md"
    :closable="canClose"
    @close="close"
  >
    <form class="upload-form" novalidate @submit.prevent="submit">
      <div class="upload-form__field">
        <span class="ui-label">图片文件</span>
        <label
          class="upload-drop"
          :class="{ 'upload-drop--active': dragging, 'upload-drop--selected': Boolean(previewUrl) }"
          @dragover.prevent="dragging = true"
          @dragleave.prevent="dragging = false"
          @drop.prevent="onDrop"
        >
          <input
            ref="fileInput"
            class="sr-only"
            type="file"
            accept="image/jpeg,image/png,.jpg,.jpeg,.png"
            :disabled="submitting"
            @change="onFileChange"
          />

          <template v-if="previewUrl">
            <img class="upload-drop__preview" :src="previewUrl" alt="待上传图片预览" />
            <span class="upload-drop__info">
              <span class="upload-drop__name">{{ file?.name }}</span>
              <span class="upload-drop__meta">
                {{ file ? formatBytes(file.size) : '' }} · 点击可重新选择
              </span>
            </span>
            <button
              type="button"
              class="ui-btn ui-btn--ghost ui-btn--sm upload-drop__clear"
              :disabled="submitting"
              @click.prevent.stop="clearFile"
            >
              <X :size="14" aria-hidden="true" />
              移除
            </button>
          </template>

          <template v-else>
            <UploadCloud :size="28" class="upload-drop__icon" aria-hidden="true" />
            <span class="upload-drop__title">点击选择图片，或拖拽到此处</span>
            <span class="upload-drop__meta">支持 JPG / PNG，单张不超过 5MB；上传后自动缩放到最大 960×576 并压缩</span>
          </template>
        </label>
        <p v-if="fileError" class="ui-field-error">
          <TriangleAlert :size="14" aria-hidden="true" />
          {{ fileError }}
        </p>
      </div>

      <div class="upload-form__row">
        <div class="upload-form__field">
          <label class="ui-label" for="resource-upload-type">验证码类型</label>
          <select id="resource-upload-type" v-model="captchaType" class="ui-select" :disabled="submitting">
            <option v-for="type in RESOURCE_CAPTCHA_TYPES" :key="type" :value="type">
              {{ captchaTypeLabel(type) }}（{{ type }}）
            </option>
          </select>
          <p v-if="captchaType === 'ALL'" class="ui-hint">
            ALL 为通用资源：服务端 reload 后会注入 SLIDER / ROTATE / CONCAT / WORD_IMAGE_CLICK 四个图片类型池。
          </p>
          <p v-else class="ui-hint">仅用于 {{ captchaTypeLabel(captchaType) }} 类型。</p>
        </div>

        <div class="upload-form__field">
          <label class="ui-label" for="resource-upload-tag">标签</label>
          <input
            id="resource-upload-tag"
            v-model="tag"
            class="ui-input mono"
            type="text"
            maxlength="64"
            placeholder="default"
            :disabled="submitting"
          />
          <p class="ui-hint">默认 default；用于按标签取图，最长 64 字符。</p>
        </div>
      </div>

      <fieldset class="upload-form__field upload-form__storage">
        <legend class="ui-label">存储方式</legend>
        <div class="storage-options">
          <label
            v-for="option in UPLOAD_STORAGE_OPTIONS"
            :key="option.value"
            class="storage-option"
            :class="{ 'storage-option--active': storageType === option.value }"
          >
            <input
              v-model="storageType"
              class="storage-option__radio"
              type="radio"
              name="resource-storage"
              :value="option.value"
              :disabled="submitting"
            />
            <span class="storage-option__icon" aria-hidden="true">
              <HardDrive v-if="option.value === 'LOCAL'" :size="18" />
              <Cloud v-else :size="18" />
            </span>
            <span class="storage-option__text">
              <span class="storage-option__label">{{ option.label }}</span>
              <span class="storage-option__hint">{{ option.hint }}</span>
            </span>
          </label>
        </div>
        <p v-if="storageType === 'OSS'" class="upload-form__oss-note">
          <Cloud :size="14" aria-hidden="true" />
          又拍云未配置时上传会失败，服务端会返回具体原因（如“OSS 未启用或配置不完整”）。
        </p>
      </fieldset>

      <div v-if="errorTitle" class="ui-error-panel" role="alert">
        <TriangleAlert :size="18" aria-hidden="true" />
        <div>
          <p class="ui-error-panel__title">{{ errorTitle }}</p>
          <p class="ui-error-panel__message">{{ errorMessage }}</p>
          <p v-if="errorHint" class="ui-error-panel__hint">{{ errorHint }}</p>
        </div>
      </div>

      <p class="upload-form__meta">
        <FileImage :size="14" aria-hidden="true" />
        上传成功后资源默认启用；可随时在列表中停用或删除。
      </p>

      <button type="submit" class="sr-only">上传</button>
    </form>

    <template #footer>
      <button
        type="button"
        class="ui-btn ui-btn--outline"
        data-autofocus
        :disabled="submitting"
        @click="close"
      >
        取消
      </button>
      <button type="button" class="ui-btn ui-btn--primary" :disabled="submitting" @click="submit">
        <Loader2 v-if="submitting" :size="15" class="spin" aria-hidden="true" />
        {{ submitting ? '上传中…' : '上传' }}
      </button>
    </template>
  </BaseModal>
</template>

<style scoped>
.upload-form {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.upload-form__field {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.upload-form__row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: var(--space-md);
}

.upload-drop {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: var(--space-sm);
  min-height: 120px;
  padding: var(--space-md);
  border: 1px dashed var(--color-control-border);
  border-radius: var(--radius-md);
  background: var(--color-muted);
  cursor: pointer;
  text-align: center;
  transition: border-color var(--duration-fast) var(--ease-standard),
    background-color var(--duration-fast) var(--ease-standard);
}

.upload-drop:hover {
  border-color: var(--color-primary);
}

.upload-drop:focus-within {
  outline: 2px solid var(--color-ring);
  outline-offset: 2px;
}

.upload-drop--active {
  border-color: var(--color-accent-strong);
  background: var(--status-up-bg);
}

.upload-drop--selected {
  justify-content: flex-start;
  text-align: left;
  flex-wrap: nowrap;
}

.upload-drop__icon {
  color: var(--color-muted-foreground);
  flex: none;
}

.upload-drop__title {
  flex-basis: 100%;
  font-weight: 500;
  font-size: var(--text-sm);
}

.upload-drop__meta {
  flex-basis: 100%;
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.upload-drop__preview {
  width: 96px;
  aspect-ratio: 16 / 9;
  object-fit: cover;
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-border);
  flex: none;
}

.upload-drop__info {
  display: flex;
  flex-direction: column;
  gap: 2px;
  flex: 1;
  min-width: 0;
}

.upload-drop__name {
  font-size: var(--text-sm);
  overflow-wrap: anywhere;
}

.upload-drop__clear {
  flex: none;
}

.upload-form__storage {
  margin: 0;
  padding: 0;
  border: none;
}

.storage-options {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-sm);
}

.storage-option {
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
  padding: var(--space-sm) var(--space-md);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-card-solid);
  cursor: pointer;
  transition: border-color var(--duration-fast) var(--ease-standard),
    background-color var(--duration-fast) var(--ease-standard);
}

.storage-option:hover {
  border-color: var(--color-border-strong);
}

.storage-option--active {
  border-color: var(--status-up-border);
  background: var(--status-up-bg);
}

.storage-option__radio {
  margin-top: 4px;
  width: 15px;
  height: 15px;
  flex: none;
  accent-color: var(--color-accent-strong);
  cursor: pointer;
}

.storage-option__icon {
  color: var(--status-up);
  flex: none;
  margin-top: 1px;
}

.storage-option__text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.storage-option__label {
  font-size: var(--text-sm);
  font-weight: 600;
}

.storage-option__hint {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  line-height: 1.5;
}

.upload-form__oss-note {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  margin-top: var(--space-sm);
  color: var(--status-warn);
  font-size: var(--text-xs);
}

.upload-form__oss-note svg {
  flex: none;
  margin-top: 2px;
}

.upload-form__meta {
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

@media (max-width: 560px) {
  .upload-form__row,
  .storage-options {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
