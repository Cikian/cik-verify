<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import {
  Eye,
  Loader2,
  Play,
  RefreshCw,
  Settings2,
  Square,
  Trash2,
  Upload,
  UploadCloud,
} from 'lucide-vue-next'
import BaseModal from '@/components/ui/BaseModal.vue'
import ConfirmDialog from '@/components/ui/ConfirmDialog.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import ErrorState from '@/components/ui/ErrorState.vue'
import SkeletonBlock from '@/components/ui/SkeletonBlock.vue'
import TablePagination from '@/components/ui/TablePagination.vue'
import ResourceThumb from '@/components/resource/ResourceThumb.vue'
import BatchUploadDialog from '@/components/resource/BatchUploadDialog.vue'
import UploadResourceDialog from '@/components/resource/UploadResourceDialog.vue'
import { adminApi } from '@/api/admin'
import { toErrorDisplay } from '@/api/errors'
import {
  RESOURCE_CAPTCHA_TYPES,
  captchaTypeLabel,
  resourceStorageLabel,
  type BatchUploadResult,
  type ResourceItem,
} from '@/api/types'
import { pushToast } from '@/stores/toast'
import { validateOssThumbnailSuffix } from '@/utils/validation'
import {
  EMPTY_PLACEHOLDER,
  formatBytes,
  formatDateTime,
  formatNumber,
  formatTime,
} from '@/utils/format'

const resources = ref<ResourceItem[]>([])
const loading = ref(false)
const lastLoadedAt = ref<number | null>(null)

const errorTitle = ref('')
const errorMessage = ref('')
const errorHint = ref('')
const errorRetryable = ref(false)

const activeType = ref('')
const uploadOpen = ref(false)
const batchUploadOpen = ref(false)
const previewOpen = ref(false)
const previewResource = ref<ResourceItem | null>(null)
const deleteTarget = ref<ResourceItem | null>(null)
const deleteLoading = ref(false)
const busyId = ref<number | null>(null)

const settingsSaved = ref('')
const settingsDraft = ref('')
const settingsLoaded = ref(false)
const settingsLoading = ref(false)
const settingsSaving = ref(false)
const settingsError = ref('')
const settingsLoadError = ref('')
const settingsInput = ref<HTMLInputElement | null>(null)

const settingsDirty = computed(() => settingsDraft.value.trim() !== settingsSaved.value)
const settingsPreview = computed(() => {
  const suffix = settingsSaved.value
  return `https://cdn.example.com/captcha/slider/example.jpg${suffix}`
})

let loadSequence = 0

const typeFilters = [
  { value: '', label: '全部资源' },
  ...RESOURCE_CAPTCHA_TYPES.map((type) => ({
    value: type,
    label: captchaTypeLabel(type),
  })),
]

const activeFilterLabel = computed(() =>
  activeType.value === '' ? '全部资源' : captchaTypeLabel(activeType.value),
)
const hasResources = computed(() => resources.value.length > 0)

/* ---- 列表分页（客户端） ---- */
const page = ref(1)
const pageSize = ref(10)
const pagedResources = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return resources.value.slice(start, start + pageSize.value)
})
watch(
  () => [activeType.value, resources.value.length],
  () => {
    const maxPage = Math.max(1, Math.ceil(resources.value.length / pageSize.value))
    if (page.value > maxPage) page.value = maxPage
    if (activeType.value) page.value = 1
  },
)
function changePage(next: number): void {
  page.value = next
}
function changePageSize(next: number): void {
  pageSize.value = next
  page.value = 1
}
const errorWithData = computed(() => Boolean(errorTitle.value) && hasResources.value)
const listUnavailable = computed(() => Boolean(errorTitle.value) && !hasResources.value)
const lastLoadedText = computed(() =>
  lastLoadedAt.value ? formatTime(lastLoadedAt.value) : '尚未同步',
)
const uploadDefaultType = computed(() => 'ALL')
const previewName = computed(() =>
  previewResource.value ? displayName(previewResource.value) : '资源预览',
)
const deleteName = computed(() =>
  deleteTarget.value ? displayName(deleteTarget.value) : '',
)

function displayName(resource: ResourceItem): string {
  return resource.originalName || `资源 #${resource.id}`
}

function dimensions(resource: ResourceItem): string {
  return resource.width && resource.height ? `${resource.width} × ${resource.height}` : '尺寸未知'
}

function sizeText(resource: ResourceItem): string {
  return resource.sizeBytes > 0 ? formatBytes(resource.sizeBytes) : EMPTY_PLACEHOLDER
}

function clearError(): void {
  errorTitle.value = ''
  errorMessage.value = ''
  errorHint.value = ''
  errorRetryable.value = false
}

async function loadResources(options: { silent?: boolean } = {}): Promise<void> {
  const sequence = (loadSequence += 1)
  loading.value = true
  if (!options.silent) clearError()
  try {
    const list = await adminApi.listResources(activeType.value)
    if (sequence !== loadSequence) return
    resources.value = list
    lastLoadedAt.value = Date.now()
    clearError()
  } catch (cause) {
    if (sequence !== loadSequence) return
    const display = toErrorDisplay(cause)
    if (!options.silent) {
      errorTitle.value = display.title
      errorMessage.value = display.message
      errorHint.value = display.hint ?? ''
      errorRetryable.value = display.retryable
    } else {
      pushToast({ kind: 'error', title: display.title, message: display.message })
    }
  } finally {
    if (sequence === loadSequence) loading.value = false
  }
}

function selectType(type: string): void {
  if (type === activeType.value) return
  activeType.value = type
  resources.value = []
  void loadResources()
}

function openUpload(): void {
  uploadOpen.value = true
}

function openBatchUpload(): void {
  batchUploadOpen.value = true
}

function handleUploaded(resource: ResourceItem): void {
  uploadOpen.value = false
  pushToast({
    kind: 'success',
    title: '资源已上传',
    message: `${displayName(resource)} 已保存为${resourceStorageLabel(resource.storageType)}资源并默认启用。`,
  })
  if (
    activeType.value &&
    activeType.value !== resource.captchaType
  ) {
    activeType.value = resource.captchaType
  }
  resources.value = []
  void loadResources()
}

function handleBatchUploaded(result: BatchUploadResult): void {
  const failed = result.failureCount
  const succeeded = result.successCount
  if (failed > 0) {
    pushToast({
      kind: 'warning',
      title: '批量上传完成（部分失败）',
      message: `成功 ${succeeded} 张，失败 ${failed} 张；失败原因已在批量上传弹窗中逐张列出，可重试失败项。`,
    })
  } else {
    pushToast({
      kind: 'success',
      title: '批量上传完成',
      message: `成功上传 ${succeeded} 张图片，服务端已刷新资源池。`,
    })
  }
  if (succeeded > 0) void loadResources({ silent: true })
}

function replaceResource(updated: ResourceItem): void {
  const index = resources.value.findIndex((item) => item.id === updated.id)
  if (index >= 0) resources.value.splice(index, 1, updated)
}

async function toggleResource(resource: ResourceItem): Promise<void> {
  if (busyId.value !== null || deleteLoading.value) return
  busyId.value = resource.id
  try {
    const updated = resource.enabled
      ? await adminApi.disableResource(resource.id)
      : await adminApi.enableResource(resource.id)
    replaceResource(updated)
    pushToast({
      kind: 'success',
      title: updated.enabled ? '资源已启用' : '资源已停用',
      message: `${displayName(updated)}（ID ${updated.id}）${
        updated.enabled ? '已恢复参与 challenge 生成' : '已停止参与 challenge 生成'
      }。`,
    })
  } catch (cause) {
    const display = toErrorDisplay(cause)
    pushToast({ kind: 'error', title: display.title, message: display.message })
  } finally {
    busyId.value = null
  }
}

function openPreview(resource: ResourceItem): void {
  previewResource.value = resource
  previewOpen.value = true
}

function closePreview(): void {
  previewOpen.value = false
  previewResource.value = null
}

function requestDelete(resource: ResourceItem): void {
  deleteTarget.value = resource
}

function cancelDelete(): void {
  if (deleteLoading.value) return
  deleteTarget.value = null
}

async function confirmDelete(): Promise<void> {
  const target = deleteTarget.value
  if (!target || deleteLoading.value) return
  deleteLoading.value = true
  try {
    await adminApi.deleteResource(target.id)
    pushToast({
      kind: 'success',
      title: '资源已删除',
      message: `${displayName(target)} 的数据库记录与存储文件已移除。`,
    })
    deleteTarget.value = null
    if (previewResource.value?.id === target.id) closePreview()
    resources.value = []
    await loadResources()
  } catch (cause) {
    const display = toErrorDisplay(cause)
    pushToast({ kind: 'error', title: display.title, message: display.message })
  } finally {
    deleteLoading.value = false
  }
}

async function loadSettings(): Promise<void> {
  settingsLoading.value = true
  settingsLoadError.value = ''
  try {
    const settings = await adminApi.getResourceSettings()
    settingsSaved.value = settings.ossThumbnailSuffix
    settingsDraft.value = settings.ossThumbnailSuffix
    settingsLoaded.value = true
    settingsError.value = ''
  } catch (cause) {
    const display = toErrorDisplay(cause)
    settingsLoadError.value = `${display.title}：${display.message}`
  } finally {
    settingsLoading.value = false
  }
}

async function saveSettings(): Promise<void> {
  if (settingsSaving.value) return
  const suffix = settingsDraft.value.trim()
  const message = validateOssThumbnailSuffix(suffix)
  if (message) {
    settingsError.value = message
    settingsInput.value?.focus()
    return
  }
  settingsSaving.value = true
  settingsError.value = ''
  try {
    const updated = await adminApi.updateResourceSettings({ ossThumbnailSuffix: suffix })
    settingsSaved.value = updated.ossThumbnailSuffix
    settingsDraft.value = updated.ossThumbnailSuffix
    pushToast({
      kind: 'success',
      title: 'OSS 缩略图后缀已保存',
      message: updated.ossThumbnailSuffix
        ? `已设置为 ${updated.ossThumbnailSuffix}；资源池已重新加载，OSS 图片将使用缩略图地址。`
        : '已清空后缀，OSS 图片使用原图地址。',
    })
    // 服务端重新加载资源池后，OSS publicUrl 可能变化，刷新列表
    void loadResources({ silent: true })
  } catch (cause) {
    const display = toErrorDisplay(cause)
    settingsError.value = `${display.title}：${display.message}`
    pushToast({ kind: 'error', title: display.title, message: display.message })
  } finally {
    settingsSaving.value = false
  }
}

onMounted(() => {
  void loadResources()
  void loadSettings()
})
</script>

<template>
  <div class="page">
    <div class="page__head">
      <div>
        <h2 class="page__title">资源管理</h2>
        <p class="page__desc">
          所有验证码背景图由验证码服务统一保存与下发，支持本地存储与又拍云（OSS）两种方式；可单张上传或一次批量上传最多 20 张。
          <span class="page__updated">最近同步 {{ lastLoadedText }}</span>
        </p>
      </div>
      <div class="page__head-actions">
        <span class="page__counts">
          当前 {{ formatNumber(resources.length) }} 条 · {{ activeFilterLabel }}
        </span>
        <button
          type="button"
          class="ui-btn ui-btn--outline ui-btn--sm"
          :disabled="loading"
          @click="loadResources()"
        >
          <RefreshCw :size="15" :class="{ spin: loading }" aria-hidden="true" />
          {{ loading ? '刷新中…' : '刷新列表' }}
        </button>
        <button type="button" class="ui-btn ui-btn--outline ui-btn--sm" :disabled="loading" @click="openUpload">
          <Upload :size="15" aria-hidden="true" />
          单张上传
        </button>
        <button type="button" class="ui-btn ui-btn--primary ui-btn--sm" @click="openBatchUpload">
          <UploadCloud :size="15" aria-hidden="true" />
          批量上传
        </button>
      </div>
    </div>

    <section class="ui-card oss-settings" aria-labelledby="oss-settings-title">
      <div class="oss-settings__head">
        <span class="oss-settings__icon" aria-hidden="true"><Settings2 :size="18" /></span>
        <div class="oss-settings__heading">
          <h3 id="oss-settings-title" class="ui-card__title">OSS 缩略图后缀</h3>
          <p class="ui-card__desc">
            仅对 OSS 资源生效，追加到 publicUrl 末尾；LOCAL / CLASSPATH 资源不受影响。保存后服务端会重新加载资源池，刷新验证码即可生效。
          </p>
        </div>
        <span v-if="settingsDirty && !settingsSaving" class="ui-badge ui-badge--warn">有未保存修改</span>
      </div>

      <div class="oss-settings__body">
        <div v-if="settingsLoading && !settingsLoaded" aria-busy="true" aria-label="OSS 设置加载中">
          <SkeletonBlock height="40px" width="100%" />
        </div>

        <div v-else-if="settingsLoadError" class="oss-settings__error">
          <p role="alert">{{ settingsLoadError }}</p>
          <button type="button" class="ui-btn ui-btn--outline ui-btn--sm" @click="loadSettings">
            <RefreshCw :size="14" aria-hidden="true" />
            重试
          </button>
        </div>

        <form v-else class="oss-settings__form" novalidate @submit.prevent="saveSettings">
          <label class="ui-label" for="oss-thumbnail-suffix">缩略图后缀</label>
          <div class="oss-settings__row">
            <input
              id="oss-thumbnail-suffix"
              ref="settingsInput"
              v-model="settingsDraft"
              class="ui-input mono"
              type="text"
              maxlength="65"
              placeholder="!default"
              autocomplete="off"
              spellcheck="false"
              :disabled="settingsSaving"
              :aria-invalid="Boolean(settingsError)"
              aria-describedby="oss-suffix-hint"
              @input="settingsError = ''"
            />
            <button
              type="submit"
              class="ui-btn ui-btn--primary"
              :disabled="settingsSaving || !settingsDirty"
            >
              <Loader2 v-if="settingsSaving" :size="15" class="spin" aria-hidden="true" />
              <Settings2 v-else :size="15" aria-hidden="true" />
              {{ settingsSaving ? '保存中…' : '保存后缀' }}
            </button>
          </div>
          <p v-if="settingsError" class="ui-field-error" role="alert">{{ settingsError }}</p>
          <p id="oss-suffix-hint" class="ui-hint">
            留空表示使用原图；非空必须以 ! 开头，长度 2~65，只允许字母、数字以及 ! _ . , - 字符。
          </p>
          <p class="oss-settings__preview">
            当前生效示例：<code class="mono">{{ settingsPreview }}</code>
            <span v-if="!settingsSaved">（未配置后缀，使用原图）</span>
          </p>
        </form>
      </div>
    </section>

    <div class="type-filter" role="group" aria-label="按资源类型筛选">
      <button
        v-for="filter in typeFilters"
        :key="filter.value"
        type="button"
        class="type-filter__btn"
        :class="{ 'type-filter__btn--active': activeType === filter.value }"
        :aria-pressed="activeType === filter.value"
        @click="selectType(filter.value)"
      >
        {{ filter.label }}
      </button>
    </div>
    <p class="type-filter__hint">
      <template v-if="activeType === 'ALL'">
        「全部（通用）」资源会在服务端 reload 时注入 SLIDER / ROTATE / CONCAT / WORD_IMAGE_CLICK 四个图片类型池。
      </template>
      <template v-else-if="activeType === ''">
        显示所有资源（通用池 + 各具体类型）；运行时具体类型会自动叠加通用池资源。
      </template>
      <template v-else>
        「{{ activeFilterLabel }}」只显示该类型专属资源；运行时还会自动叠加「全部（通用）」资源池。
      </template>
    </p>

    <ErrorState
      v-if="errorWithData"
      :title="errorTitle"
      :message="errorMessage"
      :hint="errorHint"
      :retryable="errorRetryable"
      :retrying="loading"
      @retry="loadResources()"
    />

    <section class="ui-card" aria-labelledby="resources-table-title">
      <div class="ui-card__header">
        <div>
          <h3 id="resources-table-title" class="ui-card__title">背景图资源</h3>
          <p class="ui-card__desc">
            当前显示「{{ activeFilterLabel }}」资源；停用后不再参与 challenge 生成，删除会同时移除存储文件。
          </p>
        </div>
      </div>

      <div class="ui-card__body">
        <div
          v-if="loading && !hasResources"
          class="table-skeleton"
          aria-busy="true"
          aria-label="资源列表加载中"
        >
          <SkeletonBlock height="40px" />
          <SkeletonBlock v-for="index in 5" :key="index" height="60px" />
        </div>

        <ErrorState
          v-else-if="listUnavailable"
          :title="errorTitle"
          :message="errorMessage"
          :hint="errorHint"
          :retryable="errorRetryable"
          :retrying="loading"
          @retry="loadResources()"
        />

        <EmptyState
          v-else-if="!hasResources"
          :title="`「${activeFilterLabel}」暂无资源`"
          :description="
            activeType === 'ALL'
              ? '上传 JPG / PNG 并选择「全部（通用）」后，服务端 reload 会把它注入四个图片类型池。'
              : activeType === ''
                ? '当前没有任何资源。上传时类型默认「全部（通用）」，也可以选择具体验证码类型。'
                : '上传 JPG / PNG 图片后，该类型 challenge 会从启用的资源中随机取图；运行时会叠加通用池。'
          "
        >
          <div class="empty-actions">
            <button type="button" class="ui-btn ui-btn--outline ui-btn--sm" @click="openUpload">
              <Upload :size="14" aria-hidden="true" />
              单张上传
            </button>
            <button type="button" class="ui-btn ui-btn--primary ui-btn--sm" @click="openBatchUpload">
              <UploadCloud :size="14" aria-hidden="true" />
              批量上传
            </button>
          </div>
        </EmptyState>

        <div v-else class="ui-table-wrap" :aria-busy="loading">
          <table class="ui-table resources-table">
            <caption class="sr-only">
              验证码背景图资源列表，包含预览、类型、存储方式、文件信息、状态与操作
            </caption>
            <colgroup>
              <col class="resources-col--preview" />
              <col class="resources-col--type" />
              <col class="resources-col--storage" />
              <col class="resources-col--name" />
              <col class="resources-col--size" />
              <col class="resources-col--tag" />
              <col class="resources-col--status" />
              <col class="resources-col--created" />
              <col class="resources-col--actions" />
            </colgroup>
            <thead>
              <tr>
                <th scope="col">预览</th>
                <th scope="col">类型</th>
                <th scope="col">存储方式</th>
                <th scope="col">文件名 / 尺寸</th>
                <th scope="col" class="num">大小</th>
                <th scope="col">标签</th>
                <th scope="col">状态</th>
                <th scope="col">创建时间</th>
                <th scope="col" class="resources-table__actions-head">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="resource in pagedResources" :key="resource.id" :class="{ 'resources-table__row--disabled': !resource.enabled }">
                <td>
                  <button
                    type="button"
                    class="preview-btn"
                    :aria-label="`查看资源 ${displayName(resource)} 的大图预览`"
                    @click="openPreview(resource)"
                  >
                    <ResourceThumb :resource="resource" />
                    <span class="preview-btn__overlay" aria-hidden="true">
                      <Eye :size="16" />
                    </span>
                  </button>
                </td>
                <td class="type-cell">
                  <span class="type-chip">{{ captchaTypeLabel(resource.captchaType) }}</span>
                </td>
                <td>
                  <span class="ui-badge">{{ resourceStorageLabel(resource.storageType) }}</span>
                </td>
                <td class="file-cell">
                  <span class="file-cell__name mono" :title="resource.originalName ?? undefined">
                    {{ resource.originalName || EMPTY_PLACEHOLDER }}
                  </span>
                  <span class="file-cell__meta">
                    {{ dimensions(resource) }} · {{ resource.contentType || '未知类型' }}
                  </span>
                </td>
                <td class="num">{{ sizeText(resource) }}</td>
                <td>
                  <span class="tag-chip mono">{{ resource.tag || 'default' }}</span>
                </td>
                <td>
                  <span class="ui-badge" :class="resource.enabled ? 'ui-badge--up' : 'ui-badge--down'">
                    <span class="ui-dot" aria-hidden="true" />
                    {{ resource.enabled ? '启用' : '停用' }}
                  </span>
                </td>
                <td class="mono when-cell">{{ formatDateTime(resource.createdAt) }}</td>
                <td>
                  <div class="ui-table__actions">
                    <button
                      type="button"
                      class="ui-btn ui-btn--outline ui-btn--sm"
                      :disabled="busyId === resource.id || deleteLoading"
                      :aria-label="`${resource.enabled ? '停用' : '启用'}资源 ${displayName(resource)}`"
                      @click="toggleResource(resource)"
                    >
                      <Square v-if="resource.enabled" :size="13" aria-hidden="true" />
                      <Play v-else :size="13" aria-hidden="true" />
                      {{ resource.enabled ? '停用' : '启用' }}
                    </button>
                    <button
                      type="button"
                      class="ui-btn ui-btn--ghost ui-btn--sm resource-delete"
                      :disabled="busyId === resource.id || deleteLoading"
                      :aria-label="`删除资源 ${displayName(resource)}`"
                      @click="requestDelete(resource)"
                    >
                      <Trash2 :size="13" aria-hidden="true" />
                      删除
                    </button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <TablePagination
          v-if="hasResources"
          :page="page"
          :size="pageSize"
          :total="resources.length"
          :disabled="loading"
          @update:page="changePage"
          @update:size="changePageSize"
        />

        <p class="table-hint">
          <Eye :size="14" aria-hidden="true" />
          本地/内置资源通过管理端鉴权接口（X-Admin-Session）读取后转 blob 预览，不暴露文件路径；OSS 资源直接使用公网地址。
        </p>
      </div>
    </section>

    <BatchUploadDialog
      :open="batchUploadOpen"
      :default-captcha-type="uploadDefaultType"
      @close="batchUploadOpen = false"
      @uploaded="handleBatchUploaded"
    />

    <UploadResourceDialog
      :open="uploadOpen"
      :default-captcha-type="uploadDefaultType"
      @close="uploadOpen = false"
      @uploaded="handleUploaded"
    />

    <BaseModal
      :open="previewOpen"
      :title="previewName"
      description="资源预览"
      size="md"
      @close="closePreview"
    >
      <div v-if="previewResource" class="preview">
        <ResourceThumb :resource="previewResource" large />
        <dl class="preview__meta">
          <div>
            <dt>类型</dt>
            <dd>{{ captchaTypeLabel(previewResource.captchaType) }}</dd>
          </div>
          <div>
            <dt>存储方式</dt>
            <dd>{{ resourceStorageLabel(previewResource.storageType) }}</dd>
          </div>
          <div>
            <dt>尺寸</dt>
            <dd class="mono">{{ dimensions(previewResource) }}</dd>
          </div>
          <div>
            <dt>大小</dt>
            <dd class="mono">{{ sizeText(previewResource) }}</dd>
          </div>
          <div>
            <dt>标签</dt>
            <dd class="mono">{{ previewResource.tag || 'default' }}</dd>
          </div>
          <div>
            <dt>状态</dt>
            <dd>
              <span class="ui-badge" :class="previewResource.enabled ? 'ui-badge--up' : 'ui-badge--down'">
                <span class="ui-dot" aria-hidden="true" />
                {{ previewResource.enabled ? '启用' : '停用' }}
              </span>
            </dd>
          </div>
          <div>
            <dt>创建时间</dt>
            <dd class="mono">{{ formatDateTime(previewResource.createdAt) }}</dd>
          </div>
          <div v-if="previewResource.publicUrl">
            <dt>公网地址</dt>
            <dd class="preview__url">
              <a :href="previewResource.publicUrl" target="_blank" rel="noopener noreferrer">
                {{ previewResource.publicUrl }}
              </a>
            </dd>
          </div>
        </dl>
      </div>
      <template #footer>
        <button type="button" class="ui-btn ui-btn--outline" @click="closePreview">关闭</button>
      </template>
    </BaseModal>

    <ConfirmDialog
      :open="Boolean(deleteTarget)"
      title="删除资源"
      danger
      confirm-label="确认删除"
      :loading="deleteLoading"
      @cancel="cancelDelete"
      @confirm="confirmDelete"
    >
      <p>
        确认删除 <strong>{{ deleteName }}</strong>（ID {{ deleteTarget?.id }}）？
      </p>
      <p class="delete-note">
        会同时移除数据库记录与{{ deleteTarget ? resourceStorageLabel(deleteTarget.storageType) : '' }}存储文件，删除后不可恢复。
      </p>
    </ConfirmDialog>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
}

.page__head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: var(--space-md);
}

.page__title {
  font-size: var(--text-2xl);
}

.page__desc {
  margin-top: var(--space-xs);
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
}

.page__updated {
  margin-left: var(--space-sm);
  font-family: var(--font-mono);
  font-size: var(--text-xs);
}

.page__head-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-sm);
}

.page__counts {
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
  margin-right: var(--space-xs);
}

.empty-actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-sm);
}

.oss-settings {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
  padding: var(--space-lg);
}

.oss-settings__head {
  display: flex;
  align-items: flex-start;
  gap: var(--space-md);
}

.oss-settings__icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  flex: none;
  border-radius: var(--radius-md);
  border: 1px solid var(--status-up-border);
  background: var(--status-up-bg);
  color: var(--status-up);
}

.oss-settings__heading {
  flex: 1;
  min-width: 0;
}

.oss-settings__body {
  padding-left: calc(40px + var(--space-md));
}

.oss-settings__form {
  display: flex;
  flex-direction: column;
  gap: var(--space-xs);
  max-width: 620px;
}

.oss-settings__row {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
}

.oss-settings__row .ui-input {
  flex: 1;
}

.oss-settings__row .ui-btn {
  flex: none;
  min-height: 40px;
}

.oss-settings__error {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-sm);
  padding: var(--space-sm) var(--space-md);
  border: 1px solid var(--status-down-border);
  background: var(--status-down-bg);
  border-radius: var(--radius-md);
  color: var(--status-down);
  font-size: var(--text-sm);
}

.oss-settings__preview {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  overflow-wrap: anywhere;
}

.oss-settings__preview code {
  padding: 1px 5px;
  border-radius: 5px;
  background: var(--color-muted-solid);
  color: var(--color-foreground);
}

.type-filter {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-xs);
  padding: var(--space-xs);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-pill);
  background: var(--color-card);
  -webkit-backdrop-filter: blur(var(--glass-blur));
  backdrop-filter: blur(var(--glass-blur));
  width: fit-content;
  max-width: 100%;
}

.type-filter__btn {
  min-height: 32px;
  padding: 4px 14px;
  border: 1px solid transparent;
  border-radius: var(--radius-pill);
  background: transparent;
  color: var(--color-muted-foreground);
  font-size: var(--text-sm);
  font-weight: 500;
  white-space: nowrap;
  transition: background-color var(--duration-fast) var(--ease-standard),
    color var(--duration-fast) var(--ease-standard),
    border-color var(--duration-fast) var(--ease-standard);
}

.type-filter__btn:hover {
  background: var(--color-muted);
  color: var(--color-foreground);
}

.type-filter__btn--active {
  background: var(--status-up-bg);
  border-color: var(--status-up-border);
  color: var(--status-up);
}

.type-filter__hint {
  margin: calc(-1 * var(--space-sm)) 0 0 var(--space-xs);
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  line-height: 1.6;
}

.resources-table {
  table-layout: fixed;
  width: 100%;
  min-width: 0;
}

/* 列宽按比例分配，桌面端撑满卡片、不出现横向滚动条 */
.resources-col--preview { width: 8%; }
.resources-col--type { width: 11%; }
.resources-col--storage { width: 10%; }
.resources-col--name { width: 24%; }
.resources-col--size { width: 8%; }
.resources-col--tag { width: 9%; }
.resources-col--status { width: 8%; }
.resources-col--created { width: 13%; }
.resources-col--actions { width: 9%; }

.resources-table th,
.resources-table td {
  padding-left: 12px;
  padding-right: 12px;
  overflow-wrap: anywhere;
}

.resources-table .ui-table__actions {
  flex-wrap: wrap;
  justify-content: flex-start;
}

.resources-table td.num {
  white-space: nowrap;
}

.resources-table__actions-head {
  text-align: right;
}

.resources-table__row--disabled td {
  color: var(--color-muted-foreground);
}

.resources-table__row--disabled .file-cell__name {
  color: var(--color-muted-foreground);
}

.preview-btn {
  position: relative;
  display: inline-flex;
  padding: 0;
  border: none;
  background: transparent;
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.preview-btn__overlay {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: var(--radius-sm);
  background: rgba(15, 23, 42, 0.55);
  color: #f8fafc;
  opacity: 0;
  transition: opacity var(--duration-fast) var(--ease-standard);
}

.preview-btn:hover .preview-btn__overlay,
.preview-btn:focus-visible .preview-btn__overlay {
  opacity: 1;
}

.type-cell .type-chip {
  white-space: nowrap;
}

.file-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  max-width: 260px;
}

.file-cell__name {
  font-size: var(--text-sm);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 260px;
}

.file-cell__meta {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
  white-space: nowrap;
}

.tag-chip {
  display: inline-flex;
  padding: 1px 8px;
  border-radius: var(--radius-pill);
  border: 1px solid var(--color-border);
  background: var(--color-muted-solid);
  font-size: var(--text-xs);
  white-space: nowrap;
}

.when-cell {
  white-space: nowrap;
  font-size: var(--text-xs);
}

.resource-delete {
  color: var(--color-destructive);
}

.resource-delete:hover:not(:disabled) {
  color: var(--color-destructive);
  background: var(--status-down-bg);
}

.table-hint {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  margin-top: var(--space-md);
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.table-hint svg {
  flex: none;
  margin-top: 2px;
}

.table-skeleton {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
}

.preview {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.preview__meta {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-sm) var(--space-lg);
  margin: 0;
}

.preview__meta div {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.preview__meta dt {
  color: var(--color-muted-foreground);
  font-size: var(--text-xs);
}

.preview__meta dd {
  margin: 0;
  font-size: var(--text-sm);
  overflow-wrap: anywhere;
}

.preview__url {
  word-break: break-all;
  font-size: var(--text-xs);
}

.delete-note {
  margin-top: var(--space-sm);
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

@media (max-width: 1099.98px) {
  /* 窄屏保留横向滚动，避免多列被压得不可读 */
  .resources-table {
    min-width: 1000px;
    table-layout: auto;
  }
}

@media (max-width: 720px) {
  .page__head {
    align-items: flex-start;
  }

  .page__head-actions {
    width: 100%;
  }

  .preview__meta {
    grid-template-columns: minmax(0, 1fr);
  }

  .oss-settings__head {
    flex-wrap: wrap;
  }

  .oss-settings__body {
    padding-left: 0;
  }

  .oss-settings__row {
    flex-direction: column;
    align-items: stretch;
  }

  .oss-settings__row .ui-btn {
    width: 100%;
  }
}
</style>
