<script setup lang="ts">
import { computed, ref } from 'vue'
import { ArrowRight, CheckCircle2, LoaderCircle, ShieldCheck, TriangleAlert } from 'lucide-vue-next'
import TypeIcon from '@/components/ui/TypeIcon.vue'
import {
  CaptchaCancelledError,
  CaptchaOpenError,
  openCaptcha,
} from '@/services/captcha'

type DemoType = 'SLIDER' | 'ROTATE'
type DemoState = 'idle' | 'opening' | 'success' | 'error'

const DEMO_TYPES: { type: DemoType; name: string; desc: string }[] = [
  { type: 'SLIDER', name: '滑动拼图', desc: '拖动滑块对齐缺口' },
  { type: 'ROTATE', name: '旋转验证', desc: '把图片转到正确角度' },
]

const selectedType = ref<DemoType>('SLIDER')
const state = ref<DemoState>('idle')
const errorMessage = ref('')
const ticketPreview = ref('')

const current = computed(() => DEMO_TYPES.find((item) => item.type === selectedType.value) ?? DEMO_TYPES[0])
const busy = computed(() => state.value === 'opening')

function choose(type: DemoType): void {
  if (busy.value) return
  selectedType.value = type
  if (state.value !== 'idle') state.value = 'idle'
}

async function start(): Promise<void> {
  if (busy.value) return
  state.value = 'opening'
  errorMessage.value = ''
  ticketPreview.value = ''
  try {
    const ticket = await openCaptcha(selectedType.value)
    ticketPreview.value = ticket.length > 18 ? `${ticket.slice(0, 14)}…` : ticket
    state.value = 'success'
  } catch (error) {
    if (error instanceof CaptchaCancelledError) {
      state.value = 'idle'
      return
    }
    state.value = 'error'
    errorMessage.value =
      error instanceof CaptchaOpenError ? error.message : '验证码打开失败，请稍后重试。'
  }
}
</script>

<template>
  <div class="captcha-demo">
    <div class="captcha-demo__chrome" aria-hidden="true">
      <span class="captcha-demo__dot" />
      <span class="captcha-demo__dot" />
      <span class="captcha-demo__dot" />
      <span class="captcha-demo__chrome-label mono">cdn.cap.cikian.cn/assets/tac</span>
    </div>

    <div class="captcha-demo__body">
      <div class="captcha-demo__head">
        <span class="captcha-demo__badge">
          <ShieldCheck :size="14" aria-hidden="true" />
          线上验证码 · 注册前可体验
        </span>
        <span class="captcha-demo__secure mono">appSecret 始终留在后端</span>
      </div>

      <div class="captcha-demo__switch" role="group" aria-label="选择体验的验证码类型">
        <button
          v-for="item in DEMO_TYPES"
          :key="item.type"
          type="button"
          class="captcha-demo__type"
          :class="{ 'captcha-demo__type--active': selectedType === item.type }"
          :aria-pressed="selectedType === item.type"
          :disabled="busy"
          @click="choose(item.type)"
        >
          <TypeIcon :type="item.type" :size="17" />
          <span>{{ item.name }}</span>
        </button>
      </div>

      <div class="captcha-demo__stage" aria-live="polite">
        <div class="captcha-demo__preview" aria-hidden="true">
          <span class="captcha-demo__preview-shape" :class="`captcha-demo__preview-shape--${selectedType.toLowerCase()}`" />
          <span class="captcha-demo__preview-track">
            <span class="captcha-demo__preview-knob">
              <ArrowRight :size="15" />
            </span>
          </span>
        </div>

        <div class="captcha-demo__stage-meta">
          <p class="captcha-demo__stage-title">{{ current.name }}</p>
          <p class="captcha-demo__stage-desc">{{ current.desc }}，由官方 tac 组件渲染。</p>
        </div>
      </div>

      <div v-if="state === 'success'" class="ui-notice ui-notice--success captcha-demo__result" role="status">
        <CheckCircle2 :size="18" aria-hidden="true" />
        <div>
          <p class="ui-notice__title">验证通过，已签发一次性 ticket</p>
          <p class="ui-notice__text mono">{{ ticketPreview }}</p>
          <p class="ui-notice__text">ticket 一次性、默认 120 秒有效，并绑定本次 IP 与 UA。</p>
        </div>
      </div>
      <div v-else-if="state === 'error'" class="ui-notice ui-notice--danger captcha-demo__result" role="alert">
        <TriangleAlert :size="18" aria-hidden="true" />
        <div>
          <p class="ui-notice__title">验证码未能打开</p>
          <p class="ui-notice__text">{{ errorMessage }}</p>
        </div>
      </div>
      <div v-else class="captcha-demo__hint">
        <p>体验版开放 SLIDER / ROTATE 两种类型；点击按钮会打开线上验证码弹窗。</p>
      </div>

      <div class="captcha-demo__actions">
        <button
          type="button"
          class="ui-btn ui-btn--primary ui-btn--lg captcha-demo__start"
          :disabled="busy"
          @click="start"
        >
          <LoaderCircle v-if="busy" :size="18" class="captcha-demo__spin" aria-hidden="true" />
          <ShieldCheck v-else :size="18" aria-hidden="true" />
          {{ busy ? '正在打开验证码…' : state === 'success' ? '再验证一次' : '开始验证' }}
        </button>
        <p class="captcha-demo__privacy">
          无需注册即可体验，验证过程不会收集表单信息。
        </p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.captcha-demo {
  position: relative;
  width: 100%;
  max-width: 440px;
  border-radius: var(--radius-xl);
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  box-shadow: var(--shadow-lg);
  overflow: hidden;
}

.captcha-demo::before {
  content: '';
  position: absolute;
  inset: 0 0 auto;
  height: 3px;
  background: var(--brand-gradient);
}

.captcha-demo__chrome {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 10px var(--space-md);
  border-bottom: 1px solid var(--color-border);
  background: var(--color-surface-muted);
}

.captcha-demo__dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--color-border-strong);
}

.captcha-demo__dot:first-child {
  background: #f87171;
}

.captcha-demo__dot:nth-child(2) {
  background: #fbbf24;
}

.captcha-demo__dot:nth-child(3) {
  background: #34d399;
}

.captcha-demo__chrome-label {
  margin-left: var(--space-sm);
  color: var(--color-text-subtle);
  font-size: 0.6875rem;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.captcha-demo__body {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
  padding: var(--space-lg);
}

.captcha-demo__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-sm);
}

.captcha-demo__badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border-radius: var(--radius-pill);
  border: 1px solid var(--color-info-border);
  background: var(--color-info-bg);
  color: var(--brand-700);
  font-size: var(--text-xs);
  font-weight: 600;
}

.captcha-demo__secure {
  color: var(--color-text-subtle);
  font-size: 0.6875rem;
}

.captcha-demo__switch {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--space-sm);
  padding: 4px;
  border-radius: var(--radius-md);
  background: var(--color-surface-sunken);
  border: 1px solid var(--color-border);
}

.captcha-demo__type {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 40px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  font-weight: 500;
  cursor: pointer;
  transition:
    background-color var(--duration-fast) var(--ease-standard),
    color var(--duration-fast) var(--ease-standard),
    box-shadow var(--duration-fast) var(--ease-standard);
}

.captcha-demo__type:hover:not(:disabled) {
  color: var(--color-text);
  background: rgba(255, 255, 255, 0.7);
}

.captcha-demo__type--active {
  background: var(--color-surface);
  border-color: var(--color-border);
  color: var(--brand-700);
  box-shadow: var(--shadow-xs);
}

.captcha-demo__stage {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
  padding: var(--space-md);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  background:
    radial-gradient(18rem 10rem at 80% 0%, rgba(124, 92, 255, 0.08), transparent 70%),
    var(--color-surface-muted);
}

.captcha-demo__preview {
  position: relative;
  height: 108px;
  border-radius: var(--radius-md);
  background: linear-gradient(140deg, #dfe4ff 0%, #eef0ff 42%, #e9e6ff 100%);
  overflow: hidden;
}

.captcha-demo__preview-shape {
  position: absolute;
  top: 18px;
  left: 24px;
  width: 66px;
  height: 50px;
  border-radius: 10px;
  border: 2px dashed rgba(91, 108, 255, 0.55);
  background: rgba(255, 255, 255, 0.5);
}

.captcha-demo__preview-shape--rotate {
  border-radius: 50%;
  width: 56px;
  height: 56px;
  border-style: solid;
  border-color: rgba(124, 92, 255, 0.5);
  background: conic-gradient(from 30deg, rgba(124, 92, 255, 0.35), rgba(91, 108, 255, 0.08));
}

.captcha-demo__preview-track {
  position: absolute;
  left: 24px;
  right: 24px;
  bottom: 14px;
  height: 30px;
  border-radius: var(--radius-pill);
  background: rgba(255, 255, 255, 0.72);
  border: 1px solid rgba(91, 108, 255, 0.18);
  display: flex;
  align-items: center;
  padding: 3px;
}

.captcha-demo__preview-knob {
  display: grid;
  place-items: center;
  width: 26px;
  height: 24px;
  border-radius: var(--radius-pill);
  background: var(--brand-gradient);
  color: #fff;
}

.captcha-demo__stage-meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.captcha-demo__stage-title {
  font-weight: 600;
  font-size: var(--text-sm);
}

.captcha-demo__stage-desc {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.captcha-demo__result {
  font-size: var(--text-sm);
}

.captcha-demo__hint p {
  color: var(--color-text-muted);
  font-size: var(--text-xs);
  line-height: 1.7;
}

.captcha-demo__actions {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
}

.captcha-demo__start {
  width: 100%;
}

.captcha-demo__privacy {
  color: var(--color-text-subtle);
  font-size: 0.6875rem;
  text-align: center;
}

.captcha-demo__spin {
  animation: demo-spin 0.9s linear infinite;
}

@keyframes demo-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .captcha-demo__spin {
    animation: none;
  }
}
</style>
