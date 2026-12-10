<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ImageOff, Loader2 } from 'lucide-vue-next'
import { adminApi } from '@/api/admin'
import type { ResourceItem } from '@/api/types'

/**
 * 资源缩略图/大图预览：
 * - publicUrl 非空（OSS）直接使用 img src；
 * - 否则带 X-Admin-Session fetch /resources/{id}/content，转 blob URL 并负责释放。
 * - 列表场景使用 IntersectionObserver 懒加载，避免一次打开上百个二进制请求。
 */
const props = withDefaults(
  defineProps<{
    resource: ResourceItem
    large?: boolean
  }>(),
  { large: false },
)

const root = ref<HTMLElement | null>(null)
const src = ref('')
const loading = ref(false)
const failed = ref(false)

let objectUrl: string | null = null
let observer: IntersectionObserver | null = null
let generation = 0
let started = false

const hasPublicUrl = computed(() => Boolean(props.resource.publicUrl))
const altText = computed(
  () => `资源预览：${props.resource.originalName ?? props.resource.captchaType}`,
)

function releaseObjectUrl(): void {
  if (objectUrl) {
    URL.revokeObjectURL(objectUrl)
    objectUrl = null
  }
}

async function load(): Promise<void> {
  if (started) return
  started = true
  failed.value = false
  if (hasPublicUrl.value) {
    src.value = props.resource.publicUrl ?? ''
    loading.value = false
    return
  }
  const current = (generation += 1)
  loading.value = true
  try {
    const blob = await adminApi.resourceContent(props.resource.id)
    if (current !== generation) return
    releaseObjectUrl()
    objectUrl = URL.createObjectURL(blob)
    src.value = objectUrl
  } catch {
    if (current === generation) failed.value = true
  } finally {
    if (current === generation) loading.value = false
  }
}

function startLoading(): void {
  started = false
  if (props.large || typeof IntersectionObserver !== 'function') {
    void load()
    return
  }
  observer?.disconnect()
  observer = new IntersectionObserver(
    (entries) => {
      if (entries.some((entry) => entry.isIntersecting)) {
        void load()
        observer?.disconnect()
        observer = null
      }
    },
    { rootMargin: '240px' },
  )
  if (root.value) observer.observe(root.value)
}

function handleImageError(): void {
  failed.value = true
  releaseObjectUrl()
  src.value = ''
}

function reset(): void {
  generation += 1
  observer?.disconnect()
  observer = null
  releaseObjectUrl()
  src.value = ''
  failed.value = false
  loading.value = false
  startLoading()
}

watch(
  () => [props.resource.id, props.resource.publicUrl] as const,
  () => reset(),
)

onMounted(startLoading)

onBeforeUnmount(() => {
  generation += 1
  observer?.disconnect()
  observer = null
  releaseObjectUrl()
})
</script>

<template>
  <div
    ref="root"
    class="resource-thumb"
    :class="{ 'resource-thumb--large': large, 'resource-thumb--failed': failed }"
  >
    <img v-if="src" :src="src" :alt="altText" decoding="async" @error="handleImageError" />
    <span v-else-if="loading" class="resource-thumb__state" role="status" aria-label="预览加载中">
      <Loader2 :size="large ? 22 : 16" class="spin" aria-hidden="true" />
    </span>
    <span v-else class="resource-thumb__state resource-thumb__state--error">
      <ImageOff :size="large ? 22 : 16" aria-hidden="true" />
      <span class="sr-only">{{ failed ? '预览加载失败' : '暂无预览' }}</span>
    </span>
  </div>
</template>

<style scoped>
.resource-thumb {
  position: relative;
  width: 96px;
  aspect-ratio: 16 / 9;
  flex: none;
  overflow: hidden;
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-border);
  background: var(--color-muted-solid);
}

.resource-thumb--large {
  width: 100%;
  max-height: min(58vh, 520px);
  aspect-ratio: 16 / 9;
  border-radius: var(--radius-md);
}

.resource-thumb img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.resource-thumb--large img {
  object-fit: contain;
  background: var(--color-muted-solid);
}

.resource-thumb__state {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--color-muted-foreground);
}

.resource-thumb__state--error {
  color: var(--color-border-strong);
}

.resource-thumb--failed {
  border-style: dashed;
}

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
