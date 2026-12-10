<script setup lang="ts">
import { computed, onBeforeUnmount, ref, useId, watch } from 'vue'
import { RouterLink } from 'vue-router'
import {
  Check,
  Clock3,
  KeyRound,
  Pencil,
  Power,
  RefreshCw,
  ShieldCheck,
  Trash2,
  X,
  XCircle,
} from 'lucide-vue-next'
import CodeBlock from '@/components/ui/CodeBlock.vue'
import CopyField from '@/components/ui/CopyField.vue'
import UsageChart from '@/components/ui/UsageChart.vue'
import TypeIcon from '@/components/ui/TypeIcon.vue'
import { lockScroll, unlockScroll } from '@/utils/scrollLock'
import { formatDateTime, formatNumber } from '@/utils/format'
import { validateAppName } from '@/utils/validation'
import { captchaTypeLabel } from '@/api/types'
import type { PortalApp, UsageItem } from '@/api/types'

type SnippetKey = 'js' | 'vue' | 'java'

const props = defineProps<{
  open: boolean
  app: PortalApp | null
  usage: UsageItem[]
  usageLoading: boolean
  usageError: string
  busy: boolean
}>()

const emit = defineEmits<{
  close: []
  'toggle-enabled': []
  rename: [name: string]
  rotate: []
  delete: []
  'retry-usage': []
}>()

const titleId = `app-drawer-title-${useId()}`
const closeButton = ref<HTMLButtonElement | null>(null)
const editingName = ref(false)
const nameDraft = ref('')
const nameError = ref('')
const snippetKey = ref<SnippetKey>('js')

let locked = false
let previousFocus: HTMLElement | null = null

const snippetTabs: { key: SnippetKey; label: string }[] = [
  { key: 'js', label: '原生 JS' },
  { key: 'vue', label: 'Vue 3' },
  { key: 'java', label: 'Java 后端' },
]

const allowedTypes = computed(() => props.app?.allowedTypes ?? [])

const snippets = computed(() => {
  const appId = props.app?.appId ?? 'ck3f9x2ab7'
  const type = props.app?.defaultType ?? 'SLIDER'
  return {
    js: `import { createCaptcha } from '@cikian/captcha-web'

const captcha = createCaptcha({
  challengeUrl: '/api/captcha/challenge',
  verifyUrl: '/api/captcha/verify',
  type: '${type}',
})

// 用户点击「发送验证码」等按钮时调用
const ticket = await captcha.open()
await fetch('/api/your-business', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ captchaTicket: ticket }),
})`,
    vue: `// main.ts
import { createApp } from 'vue'
import { CaptchaPlugin } from '@cikian/captcha-web/vue3'
import App from './App.vue'

createApp(App)
  .use(CaptchaPlugin, {
    challengeUrl: '/api/captcha/challenge',
    verifyUrl: '/api/captcha/verify',
    type: '${type}',
  })
  .mount('#app')

// 组件内
const captcha = useCaptcha()
const ticket = await captcha.open()`,
    java: `ck:
  captcha:
    service-url: https://cap.cikian.cn
    app-id: ${appId}
    app-secret: \${CAPTCHA_APP_SECRET}
    ticket-store: redis
    ticket-ttl-seconds: 120

# 业务接口先消费 ticket，成功后再执行业务
if (!ticketService.consume(ticket, request)) {
    throw new IllegalStateException("请先完成验证");
}`,
  } as Record<SnippetKey, string>
})

const currentSnippet = computed(() => snippets.value[snippetKey.value])

const todayTotals = computed(() => {
  const total = props.app?.usageToday ?? { challenge: 0, verify: 0 }
  return total
})

const usageTotals = computed(() => {
  let challenge = 0
  let verify = 0
  for (const item of props.usage) {
    challenge += item.challenge
    verify += item.verify
  }
  return { challenge, verify }
})

function resetNameDraft(): void {
  nameDraft.value = props.app?.name ?? ''
  editingName.value = false
  nameError.value = ''
}

watch(
  () => props.open,
  (open) => {
    if (open) {
      resetNameDraft()
      snippetKey.value = 'js'
      if (!locked) {
        lockScroll()
        locked = true
      }
      previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null
      window.addEventListener('keydown', onKeydown)
      requestAnimationFrame(() => closeButton.value?.focus())
    } else {
      release()
    }
  },
  { immediate: true },
)

watch(
  () => props.app?.name,
  () => {
    if (!editingName.value) resetNameDraft()
  },
)

function release(): void {
  if (locked) {
    unlockScroll()
    locked = false
  }
  window.removeEventListener('keydown', onKeydown)
  const target = previousFocus
  previousFocus = null
  if (target && document.contains(target)) requestAnimationFrame(() => target.focus())
}

function onKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape' && props.open) {
    event.preventDefault()
    emit('close')
  }
}

function startEdit(): void {
  if (!props.app) return
  nameDraft.value = props.app.name
  nameError.value = ''
  editingName.value = true
}

function cancelEdit(): void {
  resetNameDraft()
}

function saveName(): void {
  if (props.busy) return
  const error = validateAppName(nameDraft.value)
  if (error) {
    nameError.value = error
    return
  }
  if (nameDraft.value.trim() === props.app?.name) {
    editingName.value = false
    return
  }
  emit('rename', nameDraft.value.trim())
}

function close(): void {
  emit('close')
}

onBeforeUnmount(() => {
  if (locked) release()
})
</script>

<template>
  <Teleport to="body">
    <Transition name="drawer">
      <div v-if="open && app" class="drawer-root">
        <div class="drawer-overlay" aria-hidden="true" @mousedown.self="close" />

        <aside
          class="drawer"
          role="dialog"
          aria-modal="true"
          :aria-labelledby="titleId"
          tabindex="-1"
        >
          <header class="drawer__head">
            <div class="drawer__head-main">
              <span class="drawer__icon" aria-hidden="true">
                <TypeIcon :type="app.defaultType" :size="22" />
              </span>
              <div class="drawer__titles">
                <div v-if="!editingName" class="drawer__name-row">
                  <h2 :id="titleId" class="drawer__name">{{ app.name }}</h2>
                  <button
                    type="button"
                    class="drawer__edit-name"
                    aria-label="重命名应用"
                    title="重命名应用"
                    @click="startEdit"
                  >
                    <Pencil :size="14" aria-hidden="true" />
                  </button>
                </div>
                <form v-else class="drawer__name-form" @submit.prevent="saveName">
                  <input
                    v-model="nameDraft"
                    class="ui-input drawer__name-input"
                    maxlength="40"
                    aria-label="应用名称"
                    data-autofocus
                  />
                  <button type="submit" class="ui-btn ui-btn--primary ui-btn--sm" :disabled="busy">
                    <Check :size="14" aria-hidden="true" />
                    保存
                  </button>
                  <button type="button" class="ui-btn ui-btn--ghost ui-btn--sm" @click="cancelEdit">
                    <X :size="14" aria-hidden="true" />
                  </button>
                </form>
                <p v-if="nameError" class="ui-field-error">{{ nameError }}</p>
                <div class="drawer__status-row">
                  <span class="ui-badge" :class="app.enabled ? 'ui-badge--success' : 'ui-badge--danger'">
                    <span class="ui-dot" aria-hidden="true" />
                    {{ app.enabled ? '已启用' : '已停用' }}
                  </span>
                  <span class="mono drawer__app-id">{{ app.appId }}</span>
                </div>
              </div>
            </div>
            <button ref="closeButton" type="button" class="drawer__close" aria-label="关闭详情" @click="close">
              <X :size="19" aria-hidden="true" />
            </button>
          </header>

          <div class="drawer__body">
            <!-- 概览 -->
            <section class="drawer__section">
              <h3 class="drawer__section-title">应用概览</h3>
              <dl class="kv">
                <div class="kv__item">
                  <dt>默认类型</dt>
                  <dd>{{ captchaTypeLabel(app.defaultType) }}</dd>
                </div>
                <div class="kv__item">
                  <dt>允许类型</dt>
                  <dd class="kv__types">
                    <span v-for="type in allowedTypes" :key="type" class="ui-badge ui-badge--brand">
                      {{ captchaTypeLabel(type) }}
                    </span>
                  </dd>
                </div>
                <div class="kv__item">
                  <dt>Ticket TTL</dt>
                  <dd class="mono">{{ app.ticketTtlSeconds }} 秒</dd>
                </div>
                <div class="kv__item">
                  <dt>配额</dt>
                  <dd class="mono">
                    {{ app.quotas.challengePerMinute }}/分 · {{ app.quotas.verifyPerMinute }}/分 ·
                    {{ formatNumber(app.quotas.challengePerDay) }}/日
                  </dd>
                </div>
                <div class="kv__item">
                  <dt>创建时间</dt>
                  <dd>{{ formatDateTime(app.createdAt) }}</dd>
                </div>
                <div class="kv__item">
                  <dt>最近更新</dt>
                  <dd>{{ formatDateTime(app.updatedAt) }}</dd>
                </div>
              </dl>
            </section>

            <!-- 凭证 -->
            <section class="drawer__section">
              <div class="drawer__section-head">
                <h3 class="drawer__section-title">应用凭证</h3>
                <span class="ui-badge">
                  <ShieldCheck :size="12" aria-hidden="true" />
                  secret 不在页面保存
                </span>
              </div>

              <CopyField
                :value="app.appId"
                label="appId（可公开，用于后端标识应用）"
                copy-label="复制 appId"
              />

              <div class="credential-note ui-notice ui-notice--info">
                <KeyRound :size="18" aria-hidden="true" />
                <div>
                  <p class="ui-notice__title">appSecret 仅在创建或轮换时展示一次</p>
                  <p class="ui-notice__text">
                    出于安全考虑，服务端不提供 secret 查询接口。如果已丢失，请轮换生成新 secret；
                    旧 secret 保留 7 天用于平滑切换。
                  </p>
                </div>
              </div>

              <button
                type="button"
                class="ui-btn ui-btn--secondary"
                :disabled="busy"
                @click="emit('rotate')"
              >
                <RefreshCw :size="16" aria-hidden="true" />
                轮换 Secret
              </button>
            </section>

            <!-- 今日与趋势 -->
            <section class="drawer__section">
              <div class="drawer__section-head">
                <h3 class="drawer__section-title">用量趋势（近 14 天）</h3>
                <span class="drawer__usage-today mono">
                  今日 {{ formatNumber(todayTotals.challenge) }} / {{ formatNumber(todayTotals.verify) }}
                </span>
              </div>

              <div v-if="usageLoading" class="drawer__usage-loading">加载用量数据…</div>
              <div v-else-if="usageError" class="drawer__usage-error">
                <p>{{ usageError }}</p>
                <button type="button" class="ui-btn ui-btn--secondary ui-btn--sm" @click="emit('retry-usage')">
                  重试
                </button>
              </div>
              <template v-else>
                <UsageChart :items="usage" :height="220" />
                <p class="drawer__usage-total mono">
                  区间合计：挑战 {{ formatNumber(usageTotals.challenge) }} · 校验
                  {{ formatNumber(usageTotals.verify) }}
                </p>
              </template>
            </section>

            <!-- 接入代码 -->
            <section class="drawer__section">
              <div class="drawer__section-head">
                <h3 class="drawer__section-title">接入代码</h3>
                <span class="ui-badge ui-badge--brand">
                  <Clock3 :size="12" aria-hidden="true" />
                  5 分钟接入
                </span>
              </div>

              <div class="snippet-tabs" role="tablist" aria-label="接入代码示例">
                <button
                  v-for="tab in snippetTabs"
                  :key="tab.key"
                  type="button"
                  role="tab"
                  class="snippet-tabs__tab"
                  :class="{ 'snippet-tabs__tab--active': snippetKey === tab.key }"
                  :aria-selected="snippetKey === tab.key"
                  @click="snippetKey = tab.key"
                >
                  {{ tab.label }}
                </button>
              </div>

              <CodeBlock :code="currentSnippet" :label="snippetTabs.find((tab) => tab.key === snippetKey)?.label" />

              <p class="drawer__snippet-hint">
                前端只调用你的同源 <code class="mono">/api/captcha/challenge</code> 与
                <code class="mono">/api/captcha/verify</code>；appSecret 仅由后端使用。完整说明见
                <RouterLink :to="{ name: 'docs' }">接入文档</RouterLink>。
              </p>
            </section>

            <!-- 危险区 -->
            <section class="drawer__section drawer__section--danger">
              <h3 class="drawer__section-title">危险操作</h3>
              <div class="danger-row">
                <div>
                  <p class="danger-row__title">删除应用</p>
                  <p class="danger-row__desc">应用及其类型/配额配置会立即失效，无法恢复。</p>
                </div>
                <button type="button" class="ui-btn ui-btn--danger ui-btn--sm" :disabled="busy" @click="emit('delete')">
                  <Trash2 :size="15" aria-hidden="true" />
                  删除应用
                </button>
              </div>
            </section>
          </div>

          <footer class="drawer__foot">
            <button
              type="button"
              class="ui-btn"
              :class="app.enabled ? 'ui-btn--outline' : 'ui-btn--primary'"
              :disabled="busy"
              @click="emit('toggle-enabled')"
            >
              <Power :size="16" aria-hidden="true" />
              {{ app.enabled ? '停用应用' : '启用应用' }}
            </button>
            <button type="button" class="ui-btn ui-btn--ghost" @click="close">
              <XCircle :size="16" aria-hidden="true" />
              关闭
            </button>
          </footer>
        </aside>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.drawer-root {
  position: fixed;
  inset: 0;
  z-index: var(--z-dialog);
}

.drawer-overlay {
  position: absolute;
  inset: 0;
  background: var(--color-overlay);
  -webkit-backdrop-filter: blur(2px);
  backdrop-filter: blur(2px);
}

.drawer {
  position: absolute;
  inset: 0 0 0 auto;
  display: flex;
  flex-direction: column;
  width: min(620px, 100vw);
  background: var(--color-surface);
  border-left: 1px solid var(--color-border);
  box-shadow: var(--shadow-xl);
}

.drawer:focus {
  outline: none;
}

.drawer__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
  padding: var(--space-lg);
  border-bottom: 1px solid var(--color-border);
  flex: none;
}

.drawer__head-main {
  display: flex;
  gap: var(--space-md);
  min-width: 0;
}

.drawer__icon {
  display: grid;
  place-items: center;
  width: 44px;
  height: 44px;
  flex: none;
  border-radius: var(--radius-md);
  background: var(--brand-gradient-soft);
  color: var(--brand-600);
}

.drawer__titles {
  min-width: 0;
}

.drawer__name-row {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  min-width: 0;
}

.drawer__name {
  font-size: var(--text-xl);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.drawer__edit-name {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  flex: none;
  border: none;
  border-radius: var(--radius-xs);
  background: transparent;
  color: var(--color-text-muted);
  cursor: pointer;
}

.drawer__edit-name:hover {
  background: var(--color-bg-soft);
  color: var(--brand-700);
}

.drawer__name-form {
  display: flex;
  align-items: center;
  gap: var(--space-xs);
}

.drawer__name-input {
  min-width: 160px;
  min-height: 34px;
  padding: 4px 8px;
}

.drawer__status-row {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  margin-top: 6px;
  flex-wrap: wrap;
}

.drawer__app-id {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.drawer__close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  flex: none;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-surface);
  color: var(--color-text-muted);
  cursor: pointer;
}

.drawer__close:hover {
  background: var(--color-bg-soft);
  color: var(--color-text);
}

.drawer__body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: var(--space-lg);
  display: flex;
  flex-direction: column;
  gap: var(--space-xl);
}

.drawer__section {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.drawer__section--danger {
  padding: var(--space-md);
  border: 1px solid var(--color-danger-border);
  border-radius: var(--radius-md);
  background: var(--color-danger-bg);
}

.drawer__section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-sm);
  flex-wrap: wrap;
}

.drawer__section-title {
  font-size: var(--text-sm);
  font-weight: 600;
  letter-spacing: 0.02em;
}

.drawer__section--danger .drawer__section-title {
  color: var(--color-danger);
}

.kv {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-sm) var(--space-md);
  margin: 0;
}

.kv__item {
  padding: var(--space-sm) var(--space-md);
  border-radius: var(--radius-sm);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
}

.kv dt {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.kv dd {
  margin: 2px 0 0;
  font-size: var(--text-sm);
  color: var(--color-text);
  overflow-wrap: anywhere;
}

.kv__types {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.credential-note {
  align-items: flex-start;
}

.drawer__usage-today {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.drawer__usage-loading {
  padding: var(--space-lg);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  text-align: center;
}

.drawer__usage-error {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--space-sm);
  padding: var(--space-lg);
  color: var(--color-danger);
  font-size: var(--text-sm);
  text-align: center;
}

.drawer__usage-total {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.snippet-tabs {
  display: inline-flex;
  gap: 2px;
  padding: 3px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-border);
  background: var(--color-surface-sunken);
  width: fit-content;
}

.snippet-tabs__tab {
  border: none;
  border-radius: var(--radius-xs);
  padding: 5px 12px;
  background: transparent;
  color: var(--color-text-muted);
  font-size: var(--text-xs);
  cursor: pointer;
  transition:
    background-color var(--duration-fast) var(--ease-standard),
    color var(--duration-fast) var(--ease-standard);
}

.snippet-tabs__tab:hover {
  color: var(--color-text);
}

.snippet-tabs__tab--active {
  background: var(--color-surface);
  color: var(--brand-700);
  box-shadow: var(--shadow-xs);
  font-weight: 600;
}

.drawer__snippet-hint {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
  line-height: 1.7;
}

.drawer__snippet-hint code {
  color: var(--color-text);
}

.drawer__foot {
  display: flex;
  justify-content: space-between;
  gap: var(--space-sm);
  padding: var(--space-md) var(--space-lg);
  border-top: 1px solid var(--color-border);
  background: var(--color-surface-muted);
  flex: none;
}

.danger-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-md);
  flex-wrap: wrap;
}

.danger-row__title {
  font-weight: 600;
  font-size: var(--text-sm);
  color: var(--color-text);
}

.danger-row__desc {
  margin-top: 2px;
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.drawer-enter-active,
.drawer-leave-active {
  transition: opacity var(--duration-base) var(--ease-standard);
}

.drawer-enter-active .drawer,
.drawer-leave-active .drawer {
  transition: transform var(--duration-slow) var(--ease-standard);
}

.drawer-enter-from,
.drawer-leave-to {
  opacity: 0;
}

.drawer-enter-from .drawer,
.drawer-leave-to .drawer {
  transform: translateX(24px);
}

@media (max-width: 640px) {
  .drawer {
    width: 100vw;
    border-left: none;
  }

  .drawer__body {
    padding: var(--space-md);
  }

  .kv {
    grid-template-columns: 1fr;
  }

  .drawer__foot {
    padding: var(--space-sm) var(--space-md);
  }
}

@media (prefers-reduced-motion: reduce) {
  .drawer-enter-active,
  .drawer-leave-active,
  .drawer-enter-active .drawer,
  .drawer-leave-active .drawer {
    transition-duration: 0.001ms;
  }
}
</style>
