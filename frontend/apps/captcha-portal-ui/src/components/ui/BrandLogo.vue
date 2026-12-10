<script setup lang="ts">
import { ShieldCheck } from 'lucide-vue-next'

withDefaults(
  defineProps<{
    size?: 'sm' | 'md' | 'lg'
    /** 是否显示 “CikVerify” 文字 */
    text?: boolean
    /** 副标题（如“客户门户”） */
    subtitle?: string
  }>(),
  { size: 'md', text: true, subtitle: '' },
)
</script>

<template>
  <span class="brand" :class="`brand--${size}`">
    <span class="brand__mark" aria-hidden="true">
      <ShieldCheck :size="size === 'sm' ? 18 : size === 'lg' ? 26 : 22" />
    </span>
    <span v-if="text" class="brand__text">
      <span class="brand__name">CikVerify</span>
      <span v-if="subtitle" class="brand__subtitle">{{ subtitle }}</span>
    </span>
  </span>
</template>

<style scoped>
.brand {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  color: var(--color-text);
  text-decoration: none;
}

.brand__mark {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  border-radius: 11px;
  background: var(--brand-gradient);
  color: #fff;
  box-shadow: 0 6px 16px rgba(91, 108, 255, 0.3);
  flex: none;
}

.brand--lg .brand__mark {
  width: 46px;
  height: 46px;
  border-radius: 13px;
}

.brand--sm .brand__mark {
  width: 30px;
  height: 30px;
  border-radius: 9px;
  box-shadow: 0 4px 10px rgba(91, 108, 255, 0.24);
}

.brand__text {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.brand__name {
  font-family: var(--font-display);
  font-weight: 700;
  font-size: 1.0625rem;
  letter-spacing: -0.01em;
}

.brand--lg .brand__name {
  font-size: 1.1875rem;
}

.brand__subtitle {
  margin-top: 2px;
  color: var(--color-text-muted);
  font-size: 0.6875rem;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}
</style>
