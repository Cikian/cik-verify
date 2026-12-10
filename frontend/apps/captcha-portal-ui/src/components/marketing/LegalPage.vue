<script setup lang="ts">
import { RouterLink } from 'vue-router'
import { ArrowLeft, FileText } from 'lucide-vue-next'
import type { LegalSection } from './legalTypes'

withDefaults(
  defineProps<{
    title: string
    updatedAt: string
    intro?: string
    sections: LegalSection[]
  }>(),
  { intro: '' },
)
</script>

<template>
  <article class="legal">
    <div class="container legal__container">
      <RouterLink to="/" class="legal__back">
        <ArrowLeft :size="15" aria-hidden="true" />
        返回首页
      </RouterLink>

      <header class="legal__head">
        <span class="ui-badge ui-badge--warning">
          <FileText :size="12" aria-hidden="true" />
          占位文本 · 正式上线前替换
        </span>
        <h1 class="legal__title">{{ title }}</h1>
        <p class="legal__updated">最后更新：{{ updatedAt }}</p>
        <p v-if="intro" class="legal__intro">{{ intro }}</p>
      </header>

      <div class="legal__notice ui-notice ui-notice--warning">
        <FileText :size="18" aria-hidden="true" />
        <div>
          <p class="ui-notice__title">内容说明</p>
          <p class="ui-notice__text">
            本页为 CikVerify 客户门户的占位条款，用于展示页面结构与信息层级，
            不构成实际法律承诺。正式上线前应由法务根据业务模式、数据处理方式与适用法律替换为正式文本。
          </p>
        </div>
      </div>

      <div class="legal__body">
        <section v-for="section in sections" :key="section.title" class="legal__section">
          <h2 class="legal__section-title">{{ section.title }}</h2>
          <p v-for="paragraph in section.paragraphs ?? []" :key="paragraph" class="legal__paragraph">
            {{ paragraph }}
          </p>
          <ul v-if="section.items && section.items.length > 0" class="legal__list">
            <li v-for="item in section.items" :key="item">{{ item }}</li>
          </ul>
        </section>
      </div>

      <footer class="legal__foot">
        <p>如对本页内容有疑问，可通过门户页脚邮箱联系平台支持。</p>
        <RouterLink :to="{ name: 'register' }" class="ui-btn ui-btn--secondary ui-btn--sm">
          返回注册
        </RouterLink>
      </footer>
    </div>
  </article>
</template>

<style scoped>
.legal {
  padding-block: var(--space-2xl) var(--space-3xl);
}

.legal__container {
  max-width: 860px;
}

.legal__back {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--color-text-muted);
  font-size: var(--text-sm);
}

.legal__head {
  margin-top: var(--space-lg);
}

.legal__title {
  margin-top: var(--space-md);
  font-size: clamp(1.8rem, 1.4rem + 1.4vw, 2.4rem);
}

.legal__updated {
  margin-top: var(--space-sm);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
}

.legal__intro {
  margin-top: var(--space-md);
  color: var(--color-text-secondary);
  font-size: var(--text-md);
  line-height: 1.85;
}

.legal__notice {
  margin-top: var(--space-lg);
}

.legal__body {
  margin-top: var(--space-xl);
  display: flex;
  flex-direction: column;
  gap: var(--space-xl);
}

.legal__section-title {
  font-size: var(--text-lg);
  margin-bottom: var(--space-sm);
}

.legal__paragraph {
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
  line-height: 1.9;
}

.legal__paragraph + .legal__paragraph {
  margin-top: var(--space-sm);
}

.legal__list {
  margin-top: var(--space-sm);
  padding-left: 1.25em;
  list-style: disc;
  display: flex;
  flex-direction: column;
  gap: 6px;
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
  line-height: 1.8;
}

.legal__foot {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-md);
  margin-top: var(--space-2xl);
  padding-top: var(--space-lg);
  border-top: 1px solid var(--color-border);
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

@media (max-width: 640px) {
  .legal {
    padding-block: var(--space-lg) var(--space-2xl);
  }
}
</style>
