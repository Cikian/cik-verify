<script setup lang="ts">
import { ChevronDown } from 'lucide-vue-next'

const faqs = [
  {
    question: '体验版和专业版有什么区别？',
    answer:
      '体验版免费，可创建 1 个应用，仅开放 SLIDER（滑动拼图）与 ROTATE（旋转验证）两种类型，配额为挑战 30 次/分钟、校验 60 次/分钟、每日 5000 次挑战。专业版将提供更多应用数量、更高配额与全部 5 种验证码类型，目前显示为「即将上线」。',
  },
  {
    question: 'appSecret 会保存在浏览器里吗？',
    answer:
      '不会。appId 与 appSecret 只在本控制台创建或轮换时一次性明文展示一次；secret 由你的后端配置（环境变量或配置中心）用于签名，浏览器只调用你后端的同源 /api/captcha/** 接口。',
  },
  {
    question: '验证码服务需要浏览器直接访问吗？',
    answer:
      '不需要，也不应该。浏览器只访问你后端的同源接口；你的后端用 appId / appSecret 签名后转发到验证码服务，前端通过 @cikian/captcha-web 的官方 CDN 资源渲染弹窗。',
  },
  {
    question: 'ticket 可以重复使用吗？',
    answer:
      '不可以。ticket 一次性、默认 120 秒有效，并绑定本次客户端 IP 与 UA。业务接口应先消费 ticket 成功后再执行业务；失败必须拒绝。',
  },
  {
    question: '支持哪些验证码类型？',
    answer:
      '平台支持 SLIDER（滑动拼图）、ROTATE（旋转验证）、CONCAT（滑动还原）、WORD_IMAGE_CLICK（文字点选）与 POW（工作量证明）。体验版应用默认开放前两种。',
  },
  {
    question: '后端必须用 Redis 吗？',
    answer:
      '生产环境必须。ticket 需要存放在你自己的 Redis 中以保证一次性与多实例共享；本地开发可以使用内存 ticket store。',
  },
  {
    question: '如何接入 Vue 或原生 JS？',
    answer:
      '安装 npm 包 @cikian/captcha-web 后调用 createCaptcha().open()，成功会返回 ticket；把 ticket 提交给你的业务接口，由后端消费。官方 CDN 会加载 tac 资源，无需复制静态文件。',
  },
  {
    question: '如何轮换 secret？',
    answer:
      '在「应用管理 → 应用详情」中点击「轮换 Secret」，新 secret 只展示一次；旧 secret 保留 7 天用于平滑切换，请在到期前把新 secret 更新到所有调用方。',
  },
]
</script>

<template>
  <section id="faq" class="section faq">
    <div class="container faq__layout">
      <div class="faq__head">
        <span class="section__eyebrow">FAQ</span>
        <h2 class="section__title">常见问题</h2>
        <p class="section__desc">
          没有找到答案？注册后可在控制台查看完整接入文档，或通过页脚邮箱联系平台支持。
        </p>
      </div>

      <div class="faq__list">
        <details v-for="item in faqs" :key="item.question" class="faq__item">
          <summary class="faq__summary">
            <span>{{ item.question }}</span>
            <ChevronDown :size="18" class="faq__chevron" aria-hidden="true" />
          </summary>
          <p class="faq__answer">{{ item.answer }}</p>
        </details>
      </div>
    </div>
  </section>
</template>

<style scoped>
.faq__layout {
  display: grid;
  grid-template-columns: minmax(0, 0.8fr) minmax(0, 1.2fr);
  gap: var(--space-2xl);
  align-items: start;
}

.faq__head {
  position: sticky;
  top: calc(var(--header-height) + var(--space-lg));
}

.faq__list {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
}

.faq__item {
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface);
  transition:
    border-color var(--duration-fast) var(--ease-standard),
    box-shadow var(--duration-fast) var(--ease-standard);
}

.faq__item[open] {
  border-color: var(--brand-200);
  box-shadow: var(--shadow-sm);
}

.faq__summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-md);
  padding: var(--space-md) var(--space-lg);
  font-weight: 600;
  font-size: var(--text-sm);
  cursor: pointer;
  list-style: none;
}

.faq__summary::-webkit-details-marker {
  display: none;
}

.faq__chevron {
  flex: none;
  color: var(--color-text-muted);
  transition: transform var(--duration-fast) var(--ease-standard);
}

.faq__item[open] .faq__chevron {
  transform: rotate(180deg);
  color: var(--brand-600);
}

.faq__answer {
  padding: 0 var(--space-lg) var(--space-md);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.8;
}

@media (max-width: 860px) {
  .faq__layout {
    grid-template-columns: 1fr;
    gap: var(--space-lg);
  }

  .faq__head {
    position: static;
  }
}
</style>
