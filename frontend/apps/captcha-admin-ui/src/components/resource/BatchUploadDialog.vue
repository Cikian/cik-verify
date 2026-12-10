<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import {
  CircleAlert,
  CircleCheck,
  Clock3,
  Cloud,
  FileImage,
  HardDrive,
  Images,
  Loader2,
  RotateCw,
  Trash2,
  TriangleAlert,
  UploadCloud,
  X,
} from 'lucide-vue-next'
import BaseModal from '@/components/ui/BaseModal.vue'
import { adminApi } from '@/api/admin'
import { toErrorDisplay } from '@/api/errors'
import {
  RESOURCE_BATCH_MAX_FILES,
  RESOURCE_BATCH_MAX_TOTAL_BYTES,
  RESOURCE_CAPTCHA_TYPES,
  RESOURCE_MAX_UPLOAD_BYTES,
  UPLOAD_STORAGE_OPTIONS,
  captchaTypeLabel,
  type BatchUploadResult,
  type BatchUploadResultItem,
  type ResourceStorageType,
} from '@/api/types'
import type { UploadProgress } from '@/api/client'
import { pushToast } from '@/stores/toast'
import { formatBytes } from '@/utils/format'

const props = withDefaults(
  defineProps<{
    open: boolean
    defaultCaptchaType?: string
  }>(),
  { defaultCaptchaType: 'ALL' },
)

const emit = defineEmits<{ close: []; uploaded: [result: BatchUploadResult] }>()

type ItemStatus = 'ready' | 'uploading' | 'success' | 'failed'

interface QueueItem {
  uid: number
  file: File
  previewUrl: string
  status: ItemStatus
  error: string
}

const ACCEPTED_TYPES = ['image/jpeg', 'image/png']
const STATUS_LABELS: Record<ItemStatus, string> = {
  ready: '等待上传',
  uploading: '上传中',
  success: '成功',
  failed: '失败',
}

let uidSequence = 0

const fileInput = ref<HTMLInputElement | null>(null)
const queue = ref<QueueItem[]>([])
const ignored = ref<Array<{ name: string; reason: string }>>([])
const captchaType = ref<string>('ALL')
const storageType = ref<Extract<ResourceStorageType, 'LOCAL' | 'OSS'>>('LOCAL')
const tag = ref('default')
const dragging = ref(false)
const uploading = ref(false)

const phase = ref<'idle' | 'uploading' | 'processing' | 'done'>('idle')
const progressPercent = ref(0)
const progressLoaded = ref(0)
const progressTotal = ref(0)

const requestErrorTitle = ref('')
const requestErrorMessage = ref('')
const requestErrorHint = ref('')

const canClose = computed(() => !uploading.value)
const totalBytes = computed(() => queue.value.reduce((sum, item) => sum + item.file.size, 0))
const successCount = computed(() => queue.value.filter((item) => item.status === 'success').length)
const failedCount = computed(() => queue.value.filter((item) => item.status === 'failed').length)
const uploadingCount = computed(() => queue.value.filter((item) => item.status === 'uploading').length)
const pendingCount = computed(
  () => queue.value.filter((item) => item.status === 'ready' || item.status === 'failed').length,
)
const remainingSlots = computed(() => Math.max(0, RESOURCE_BATCH_MAX_FILES - queue.value.length))
const remainingBytes = computed(() =>
  Math.max(0, RESOURCE_BATCH_MAX_TOTAL_BYTES - totalBytes.value),
)

const phaseText = computed(() => {
  if (phase.value === 'uploading') return `正在上传 ${uploadingCount.value} 张图片…`
  if (phase.value === 'processing') return '服务端处理中（压缩图片、写入资源库并刷新资源池）…'
  if (phase.value === 'done') {
    return `本批完成：成功 ${successCount.value} 张，失败 ${failedCount.value} 张`
  }
  return ''
})

function clearRequestError(): void {
  requestErrorTitle.value = ''
  requestErrorMessage.value = ''
  requestErrorHint.value = ''
}

function revokeAllPreviews(): void {
  for (const item of queue.value) URL.revokeObjectURL(item.previewUrl)
}

function resetForm(): void {
  revokeAllPreviews()
  queue.value = []
  ignored.value = []
  captchaType.value = (RESOURCE_CAPTCHA_TYPES as readonly string[]).includes(props.defaultCaptchaType)
    ? props.defaultCaptchaType
    : 'ALL'
  storageType.value = 'LOCAL'
  tag.value = 'default'
  dragging.value = false
  uploading.value = false
  phase.value = 'idle'
  progressPercent.value = 0
  progressLoaded.value = 0
  progressTotal.value = 0
  clearRequestError()
  if (fileInput.value) fileInput.value.value = ''
}

watch(
  () => props.open,
  (open) => {
    if (open) resetForm()
    else revokeAllPreviews()
  },
)

onBeforeUnmount(revokeAllPreviews)

/** 返回拒绝加入队列的原因；通过返回空字符串 */
function rejectionFor(file: File, count: number, bytes: number): string {
  const typeOk = ACCEPTED_TYPES.includes(file.type)
  const extOk = /\.(jpe?g|png)$/i.test(file.name)
  if (!typeOk && !extOk) return '仅支持 JPG / PNG 格式'
  if (file.size === 0) return '文件为空，请重新选择'
  if (file.size > RESOURCE_MAX_UPLOAD_BYTES) {
    return `单张 ${formatBytes(file.size)} 超过 5MB 上限`
  }
  if (count >= RESOURCE_BATCH_MAX_FILES) return `单批最多 ${RESOURCE_BATCH_MAX_FILES} 张`
  if (bytes + file.size > RESOURCE_BATCH_MAX_TOTAL_BYTES) return '加入后整批将超过 50MB'
  return ''
}

function addFiles(list: FileList | File[] | null | undefined): void {
  if (!list || uploading.value) return
  const files = Array.from(list)
  if (files.length === 0) return
  let count = queue.value.length
  let bytes = totalBytes.value
  const rejected: Array<{ name: string; reason: string }> = []
  const added: QueueItem[] = []
  for (const file of files) {
    const reason = rejectionFor(file, count, bytes)
    if (reason) {
      rejected.push({ name: file.name, reason })
      continue
    }
    count += 1
    bytes += file.size
    added.push({
      uid: (uidSequence += 1),
      file,
      previewUrl: URL.createObjectURL(file),
      status: 'ready',
      error: '',
    })
  }
  if (added.length > 0) queue.value.push(...added)
  ignored.value = rejected
  clearRequestError()
  if (added.length > 0 && phase.value === 'done' && pendingCount.value === 0) {
    phase.value = 'idle'
  }
}

function onFileChange(event: Event): void {
  const input = event.target as HTMLInputElement
  addFiles(input.files)
  // 允许重复选择同一文件时也触发 change
  input.value = ''
}

function onDrop(event: DragEvent): void {
  dragging.value = false
  addFiles(event.dataTransfer?.files)
}

function removeItem(uid: number): void {
  if (uploading.value) return
  const index = queue.value.findIndex((item) => item.uid === uid)
  if (index < 0) return
  URL.revokeObjectURL(queue.value[index].previewUrl)
  queue.value.splice(index, 1)
  if (queue.value.length === 0) phase.value = 'idle'
}

function clearQueue(): void {
  if (uploading.value) return
  revokeAllPreviews()
  queue.value = []
  ignored.value = []
  phase.value = 'idle'
  progressPercent.value = 0
  progressLoaded.value = 0
  progressTotal.value = 0
  clearRequestError()
}

function close(): void {
  if (!canClose.value) return
  emit('close')
}

function statusIcon(status: ItemStatus) {
  if (status === 'uploading') return Loader2
  if (status === 'success') return CircleCheck
  if (status === 'failed') return CircleAlert
  return Clock3
}

/** 把服务端逐文件结果回填到队列（results 严格按提交顺序，文件名兜底匹配） */
function applyBatchResult(sent: QueueItem[], result: BatchUploadResult): void {
  const pool: Array<BatchUploadResultItem | null> = result.results ? [...result.results] : []
  for (let index = 0; index < sent.length; index += 1) {
    const item = sent[index]
    let matched: BatchUploadResultItem | null = null
    const positional = pool[index]
    if (positional && positional.fileName === item.file.name) {
      matched = positional
      pool[index] = null
    } else {
      const fallbackIndex = pool.findIndex((entry) => entry?.fileName === item.file.name)
      if (fallbackIndex >= 0) {
        matched = pool[fallbackIndex]
        pool[fallbackIndex] = null
      } else if (positional) {
        matched = positional
        pool[index] = null
      }
    }
    if (matched?.success) {
      item.status = 'success'
      item.error = ''
    } else {
      item.status = 'failed'
      item.error = matched?.error?.msg?.trim() || '服务端未返回该文件的上传结果'
    }
  }
}

async function runUpload(items: QueueItem[]): Promise<void> {
  if (uploading.value || items.length === 0) return
  clearRequestError()
  const trimmedTag = tag.value.trim()
  if (trimmedTag.length > 64) {
    requestErrorTitle.value = '标签过长'
    requestErrorMessage.value = '标签长度不能超过 64 个字符。'
    return
  }
  if (items.length > RESOURCE_BATCH_MAX_FILES) {
    requestErrorTitle.value = '超出单批数量'
    requestErrorMessage.value = `单批最多 ${RESOURCE_BATCH_MAX_FILES} 张图片，请分批上传。`
    return
  }
  const batchBytes = items.reduce((sum, item) => sum + item.file.size, 0)
  if (batchBytes > RESOURCE_BATCH_MAX_TOTAL_BYTES) {
    requestErrorTitle.value = '超出整批大小'
    requestErrorMessage.value = '整批总大小超过 50MB，请减少文件后重试。'
    return
  }

  const sent = [...items]
  uploading.value = true
  phase.value = 'uploading'
  progressPercent.value = 0
  progressLoaded.value = 0
  progressTotal.value = batchBytes
  for (const item of sent) {
    item.status = 'uploading'
    item.error = ''
  }

  try {
    const result = await adminApi.uploadResourcesBatch(
      {
        files: sent.map((item) => item.file),
        captchaType: captchaType.value,
        storageType: storageType.value,
        tag: trimmedTag || 'default',
      },
      (progress: UploadProgress) => {
        progressPercent.value = progress.percent
        progressTotal.value = progress.total || batchBytes
        progressLoaded.value =
          progress.total > 0
            ? progress.loaded
            : Math.round((progress.percent / 100) * batchBytes)
        if (progress.percent >= 100) phase.value = 'processing'
      },
    )
    applyBatchResult(sent, result)
    phase.value = 'done'
    progressPercent.value = 100
    progressLoaded.value = progressTotal.value
    emit('uploaded', result)
  } catch (cause) {
    const display = toErrorDisplay(cause)
    for (const item of sent) {
      item.status = 'failed'
      item.error = display.message
    }
    requestErrorTitle.value = display.title
    requestErrorMessage.value = display.message
    requestErrorHint.value = display.hint ?? ''
    phase.value = 'done'
    pushToast({ kind: 'error', title: display.title, message: display.message })
  } finally {
    uploading.value = false
  }
}

function startUpload(): void {
  void runUpload(
    queue.value.filter((item) => item.status === 'ready' || item.status === 'failed'),
  )
}

function retryFailed(): void {
  void runUpload(queue.value.filter((item) => item.status === 'failed'))
}
</script>

<template>
  <BaseModal
    :open="open"
    title="批量上传背景图"
    description="一次最多 20 张 JPG / PNG，单张 ≤5MB、整批 ≤50MB；逐张展示结果，单张失败不影响其它图片。"
    size="lg"
    :closable="canClose"
    @close="close"
  >
    <div class="batch">
      <label
        class="batch-drop"
        :class="{
          'batch-drop--active': dragging,
          'batch-drop--compact': queue.length > 0,
          'batch-drop--disabled': uploading,
        }"
        @dragover.prevent="!uploading && (dragging = true)"
        @dragleave.prevent="dragging = false"
        @drop.prevent="onDrop"
      >
        <input
          ref="fileInput"
          class="sr-only"
          type="file"
          accept="image/jpeg,image/png,.jpg,.jpeg,.png"
          multiple
          :disabled="uploading"
          @change="onFileChange"
        />
        <template v-if="queue.length > 0">
          <UploadCloud :size="22" class="batch-drop__icon" aria-hidden="true" />
          <span class="batch-drop__compact-text">
            继续添加图片（还可添加 {{ remainingSlots }} 张，剩余 {{ formatBytes(remainingBytes) }}）
          </span>
        </template>
        <template v-else>
          <UploadCloud :size="30" class="batch-drop__icon" aria-hidden="true" />
          <span class="batch-drop__title">点击选择多张图片，或拖拽到此处</span>
          <span class="batch-drop__hint">
            支持 JPG / PNG；一次最多 {{ RESOURCE_BATCH_MAX_FILES }} 张，单张不超过 5MB，整批不超过 50MB
          </span>
          <span class="batch-drop__hint">
            上传后服务端自动等比缩放到最大 960×576；批量结束后只刷新一次资源池
          </span>
        </template>
      </label>

      <div class="batch-config">
        <div class="batch-config__field">
          <label class="ui-label" for="batch-upload-type">验证码类型</label>
          <select
            id="batch-upload-type"
            v-model="captchaType"
            class="ui-select"
            :disabled="uploading"
          >
            <option v-for="type in RESOURCE_CAPTCHA_TYPES" :key="type" :value="type">
              {{ captchaTypeLabel(type) }}（{{ type }}）
            </option>
          </select>
        </div>
        <div class="batch-config__field">
          <label class="ui-label" for="batch-upload-tag">标签</label>
          <input
            id="batch-upload-tag"
            v-model="tag"
            class="ui-input mono"
            type="text"
            maxlength="64"
            placeholder="default"
            :disabled="uploading"
          />
        </div>
      </div>

      <fieldset class="batch-storage">
        <legend class="ui-label">存储方式</legend>
        <div class="batch-storage__options">
          <label
            v-for="option in UPLOAD_STORAGE_OPTIONS"
            :key="option.value"
            class="batch-storage__option"
            :class="{ 'batch-storage__option--active': storageType === option.value }"
          >
            <input
              v-model="storageType"
              class="batch-storage__radio"
              type="radio"
              name="batch-resource-storage"
              :value="option.value"
              :disabled="uploading"
            />
            <span class="batch-storage__icon" aria-hidden="true">
              <HardDrive v-if="option.value === 'LOCAL'" :size="18" />
              <Cloud v-else :size="18" />
            </span>
            <span class="batch-storage__text">
              <span class="batch-storage__label">{{ option.label }}</span>
              <span class="batch-storage__hint">{{ option.hint }}</span>
            </span>
          </label>
        </div>
        <p v-if="captchaType === 'ALL'" class="ui-hint">
          ALL 为通用资源：服务端 reload 后会注入 SLIDER / ROTATE / CONCAT / WORD_IMAGE_CLICK 四个图片类型池。
        </p>
        <p v-if="storageType === 'OSS'" class="batch-storage__note">
          <Cloud :size="14" aria-hidden="true" />
          又拍云未配置时整批文件会逐张返回失败原因，可改用「本地存储」后重试。
        </p>
      </fieldset>

      <div v-if="ignored.length > 0" class="batch-ignored" role="alert">
        <TriangleAlert :size="18" class="batch-ignored__icon" aria-hidden="true" />
        <div class="batch-ignored__body">
          <p class="batch-ignored__title">以下 {{ ignored.length }} 个文件未加入队列</p>
          <ul class="batch-ignored__list">
            <li v-for="entry in ignored" :key="`${entry.name}-${entry.reason}`">
              <span class="mono">{{ entry.name }}</span>：{{ entry.reason }}
            </li>
          </ul>
        </div>
        <button type="button" class="ui-btn ui-btn--ghost ui-btn--sm" @click="ignored = []">
          知道了
        </button>
      </div>

      <section class="batch-queue" aria-labelledby="batch-queue-title">
        <div class="batch-queue__head">
          <h3 id="batch-queue-title" class="batch-queue__title">
            上传队列
            <span class="mono">{{ queue.length }} / {{ RESOURCE_BATCH_MAX_FILES }}</span>
          </h3>
          <span class="batch-queue__bytes mono">
            {{ formatBytes(totalBytes) }} / {{ formatBytes(RESOURCE_BATCH_MAX_TOTAL_BYTES) }}
          </span>
          <button
            v-if="queue.length > 0"
            type="button"
            class="ui-btn ui-btn--ghost ui-btn--sm"
            :disabled="uploading"
            @click="clearQueue"
          >
            <Trash2 :size="14" aria-hidden="true" />
            清空队列
          </button>
        </div>

        <p v-if="queue.length === 0" class="batch-queue__empty">
          <Images :size="16" aria-hidden="true" />
          队列为空。选择图片后可在这里查看缩略图、大小与逐张上传状态。
        </p>

        <ul v-else class="batch-queue__list">
          <li
            v-for="item in queue"
            :key="item.uid"
            class="batch-item"
            :class="`batch-item--${item.status}`"
          >
            <img
              class="batch-item__thumb"
              :src="item.previewUrl"
              :alt="`待上传图片预览：${item.file.name}`"
              loading="lazy"
            />
            <div class="batch-item__main">
              <span class="batch-item__name" :title="item.file.name">{{ item.file.name }}</span>
              <span class="batch-item__meta">
                <span class="mono">{{ formatBytes(item.file.size) }}</span>
                <span class="batch-item__status" :class="`batch-item__status--${item.status}`">
                  <component
                    :is="statusIcon(item.status)"
                    :size="13"
                    :class="{ spin: item.status === 'uploading' }"
                    aria-hidden="true"
                  />
                  {{ STATUS_LABELS[item.status] }}
                </span>
              </span>
              <span v-if="item.error" class="batch-item__error" role="alert">{{ item.error }}</span>
            </div>
            <button
              type="button"
              class="ui-btn ui-btn--ghost ui-btn--icon ui-btn--sm batch-item__remove"
              :aria-label="`从上传队列移除 ${item.file.name}`"
              :disabled="uploading"
              title="移除"
              @click="removeItem(item.uid)"
            >
              <X :size="15" aria-hidden="true" />
            </button>
          </li>
        </ul>
      </section>

      <section
        v-if="phase !== 'idle'"
        class="batch-progress"
        :class="{
          'batch-progress--failed': phase === 'done' && failedCount > 0,
          'batch-progress--success': phase === 'done' && failedCount === 0,
        }"
        aria-live="polite"
      >
        <div class="batch-progress__head">
          <span class="batch-progress__text">{{ phaseText }}</span>
          <span v-if="phase !== 'done'" class="mono batch-progress__percent">{{ progressPercent }}%</span>
        </div>
        <div
          class="batch-progress__track"
          role="progressbar"
          aria-label="整批上传进度"
          aria-valuemin="0"
          aria-valuemax="100"
          :aria-valuenow="progressPercent"
        >
          <span class="batch-progress__fill" :style="{ width: `${progressPercent}%` }" />
        </div>
        <div class="batch-progress__meta">
          <span class="mono">
            已上传 {{ formatBytes(progressLoaded) }} / {{ formatBytes(progressTotal) }}
          </span>
          <span>
            成功 <strong class="mono">{{ successCount }}</strong> · 失败
            <strong class="mono">{{ failedCount }}</strong> · 待上传
            <strong class="mono">{{ pendingCount }}</strong>
          </span>
        </div>
      </section>

      <div v-if="requestErrorTitle" class="ui-error-panel" role="alert">
        <TriangleAlert :size="18" aria-hidden="true" />
        <div>
          <p class="ui-error-panel__title">{{ requestErrorTitle }}</p>
          <p class="ui-error-panel__message">{{ requestErrorMessage }}</p>
          <p v-if="requestErrorHint" class="ui-error-panel__hint">{{ requestErrorHint }}</p>
        </div>
      </div>

      <p class="batch-note">
        <FileImage :size="14" aria-hidden="true" />
        上传成功后资源默认启用；单张失败可使用「重试失败项」重新提交，不会重复上传已成功的图片。
      </p>
    </div>

    <template #footer>
      <span class="batch-footer__summary">
        成功 <strong class="mono">{{ successCount }}</strong> · 失败
        <strong class="mono">{{ failedCount }}</strong> · 待上传
        <strong class="mono">{{ pendingCount }}</strong>
      </span>
      <button
        v-if="failedCount > 0 && !uploading"
        type="button"
        class="ui-btn ui-btn--outline"
        @click="retryFailed"
      >
        <RotateCw :size="15" aria-hidden="true" />
        重试失败项（{{ failedCount }}）
      </button>
      <button type="button" class="ui-btn ui-btn--outline" data-autofocus :disabled="uploading" @click="close">
        关闭
      </button>
      <button
        v-if="pendingCount > 0"
        type="button"
        class="ui-btn ui-btn--primary"
        :disabled="uploading"
        @click="startUpload"
      >
        <Loader2 v-if="uploading" :size="15" class="spin" aria-hidden="true" />
        <UploadCloud v-else :size="15" aria-hidden="true" />
        {{ uploading ? '上传中…' : `开始上传（${pendingCount} 张）` }}
      </button>
    </template>
  </BaseModal>
</template>

<style scoped>
.batch {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.batch-drop {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--space-xs);
  min-height: 132px;
  padding: var(--space-lg);
  border: 1px dashed var(--color-control-border);
  border-radius: var(--radius-md);
  background: var(--color-muted);
  cursor: pointer;
  text-align: center;
  transition: border-color var(--duration-fast) var(--ease-standard),
    background-color var(--duration-fast) var(--ease-standard);
}

.batch-drop:hover {
  border-color: var(--color-primary);
}

.batch-drop:focus-within {
  outline: 2px solid var(--color-ring);
  outline-offset: 2px;
}

.batch-drop--active {
  border-color: var(--color-accent-strong);
  background: var(--status-up-bg);
}

.batch-drop--compact {
  flex-direction: row;
  justify-content: flex-start;
  min-height: 56px;
  padding: var(--space-sm) var(--space-md);
  text-align: left;
}

.batch-drop--disabled {
  cursor: not-allowed;
  opacity: 0.7;
}

.batch-drop__icon {
  color: var(--color-muted-foreground);
  flex: none;
}

.batch-drop__title {
  font-weight: 600;
  font-size: var(--text-sm);
}

.batch-drop__hint {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  line-height: 1.6;
}

.batch-drop__compact-text {
  font-size: var(--text-sm);
  font-weight: 500;
}

.batch-config {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-md);
}

.batch-config__field {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.batch-storage {
  margin: 0;
  padding: 0;
  border: none;
  min-width: 0;
}

.batch-storage__options {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-sm);
}

.batch-storage__option {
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

.batch-storage__option:hover {
  border-color: var(--color-border-strong);
}

.batch-storage__option--active {
  border-color: var(--status-up-border);
  background: var(--status-up-bg);
}

.batch-storage__radio {
  margin-top: 4px;
  width: 15px;
  height: 15px;
  flex: none;
  accent-color: var(--color-accent-strong);
  cursor: pointer;
}

.batch-storage__icon {
  color: var(--status-up);
  flex: none;
  margin-top: 1px;
}

.batch-storage__text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.batch-storage__label {
  font-size: var(--text-sm);
  font-weight: 600;
}

.batch-storage__hint {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  line-height: 1.5;
}

.batch-storage__note {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  margin-top: var(--space-sm);
  color: var(--status-warn);
  font-size: var(--text-xs);
}

.batch-storage__note svg {
  flex: none;
  margin-top: 2px;
}

.batch-ignored {
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
  padding: var(--space-sm) var(--space-md);
  border: 1px solid var(--status-warn-border);
  background: var(--status-warn-bg);
  border-radius: var(--radius-md);
}

.batch-ignored__icon {
  flex: none;
  margin-top: 2px;
  color: var(--status-warn);
}

.batch-ignored__body {
  flex: 1;
  min-width: 0;
}

.batch-ignored__title {
  color: var(--status-warn);
  font-weight: 600;
  font-size: var(--text-sm);
}

.batch-ignored__list {
  margin: var(--space-xs) 0 0;
  padding-left: 1.2em;
  display: flex;
  flex-direction: column;
  gap: 2px;
  color: var(--color-foreground);
  font-size: var(--text-xs);
  max-height: 120px;
  overflow-y: auto;
  overflow-wrap: anywhere;
}

.batch-queue {
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  overflow: hidden;
}

.batch-queue__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-sm);
  padding: var(--space-sm) var(--space-md);
  background: var(--color-muted-solid);
  border-bottom: 1px solid var(--color-border);
}

.batch-queue__title {
  font-size: var(--text-sm);
  margin-right: auto;
}

.batch-queue__title .mono {
  margin-left: var(--space-xs);
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.batch-queue__bytes {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.batch-queue__empty {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  padding: var(--space-md);
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
}

.batch-queue__list {
  list-style: none;
  margin: 0;
  padding: 0;
  max-height: 280px;
  overflow-y: auto;
}

.batch-item {
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
  padding: var(--space-sm) var(--space-md);
  border-bottom: 1px solid var(--color-border);
}

.batch-item:last-child {
  border-bottom: none;
}

.batch-item__thumb {
  width: 60px;
  aspect-ratio: 16 / 9;
  object-fit: cover;
  flex: none;
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-border);
  background: var(--color-muted-solid);
}

.batch-item__main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.batch-item__name {
  font-size: var(--text-sm);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.batch-item__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-sm);
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.batch-item__status {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-weight: 500;
}

.batch-item__status--ready {
  color: var(--color-muted-foreground);
}

.batch-item__status--uploading {
  color: var(--color-info);
}

.batch-item__status--success {
  color: var(--status-up);
}

.batch-item__status--failed {
  color: var(--status-down);
}

.batch-item__error {
  color: var(--color-destructive);
  font-size: var(--text-xs);
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.batch-item__remove {
  flex: none;
  color: var(--color-muted-foreground);
}

.batch-item--success .batch-item__name {
  color: var(--color-muted-foreground);
}

.batch-item--failed {
  background: rgba(239, 68, 68, 0.05);
}

.batch-progress {
  padding: var(--space-sm) var(--space-md);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-card-solid);
}

.batch-progress--success {
  border-color: var(--status-up-border);
}

.batch-progress--failed {
  border-color: var(--status-warn-border);
}

.batch-progress__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-sm);
  font-size: var(--text-sm);
  font-weight: 500;
}

.batch-progress__percent {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.batch-progress__track {
  position: relative;
  height: 8px;
  margin-top: var(--space-sm);
  border-radius: var(--radius-pill);
  background: var(--color-muted-solid);
  overflow: hidden;
}

.batch-progress__fill {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: var(--color-accent-strong);
  transition: width var(--duration-base) var(--ease-standard);
}

.batch-progress--failed .batch-progress__fill {
  background: var(--status-warn);
}

.batch-progress__meta {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: var(--space-xs) var(--space-md);
  margin-top: var(--space-xs);
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.batch-progress__meta strong {
  color: var(--color-foreground);
}

.batch-note {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.batch-footer__summary {
  margin-right: auto;
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  align-self: center;
}

.batch-footer__summary strong {
  color: var(--color-foreground);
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
  .batch-config,
  .batch-storage__options {
    grid-template-columns: minmax(0, 1fr);
  }

  .batch-footer__summary {
    flex-basis: 100%;
    margin-right: 0;
  }
}
</style>
