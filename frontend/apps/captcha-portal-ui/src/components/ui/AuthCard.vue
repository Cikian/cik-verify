<script setup lang="ts">
import { RouterLink } from 'vue-router'
import BrandLogo from '@/components/ui/BrandLogo.vue'

withDefaults(
  defineProps<{
    title: string
    description?: string
    /** 表单更宽（找回密码等） */
    wide?: boolean
  }>(),
  { description: '', wide: false },
)
</script>

<template>
  <section class="auth-card ui-card ui-card--raised" :class="{ 'auth-card--wide': wide }">
    <RouterLink to="/" class="auth-card__logo" aria-label="返回首页">
      <BrandLogo />
    </RouterLink>

    <header class="auth-card__head">
      <h1 class="auth-card__title">{{ title }}</h1>
      <p v-if="description" class="auth-card__desc">{{ description }}</p>
    </header>

    <div class="auth-card__body">
      <slot />
    </div>

    <footer v-if="$slots.footer" class="auth-card__footer">
      <slot name="footer" />
    </footer>
  </section>
</template>

<style scoped>
.auth-card {
  width: 100%;
  max-width: 440px;
  padding: var(--space-xl);
  border-radius: var(--radius-xl);
}

.auth-card--wide {
  max-width: 480px;
}

.auth-card__logo {
  display: none;
  width: fit-content;
  color: inherit;
  margin-bottom: var(--space-lg);
}

.auth-card__head {
  margin-bottom: var(--space-lg);
}

.auth-card__title {
  font-size: var(--text-2xl);
}

.auth-card__desc {
  margin-top: var(--space-sm);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.7;
}

.auth-card__body {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.auth-card__footer {
  margin-top: var(--space-lg);
  padding-top: var(--space-md);
  border-top: 1px solid var(--color-border);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  text-align: center;
}

@media (max-width: 1023.98px) {
  .auth-card__logo {
    display: block;
  }
}

@media (max-width: 560px) {
  .auth-card {
    padding: var(--space-lg);
    border-radius: var(--radius-lg);
  }
}
</style>
