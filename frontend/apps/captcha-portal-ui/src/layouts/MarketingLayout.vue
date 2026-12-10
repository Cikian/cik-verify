<script setup lang="ts">
import { onMounted } from 'vue'
import { RouterView } from 'vue-router'
import MarketingHeader from '@/components/layout/MarketingHeader.vue'
import MarketingFooter from '@/components/layout/MarketingFooter.vue'
import { useSession } from '@/stores/session'

const { ensureSession } = useSession()

onMounted(() => {
  // 静默探测登录态：已登录时导航显示「进入控制台」；未登录/网络异常均不打扰营销页
  void ensureSession().catch(() => undefined)
})
</script>

<template>
  <div class="marketing-layout">
    <a class="skip-link" href="#main-content">跳到主内容</a>
    <MarketingHeader />

    <main id="main-content" class="marketing-layout__main" tabindex="-1">
      <RouterView v-slot="{ Component }">
        <Transition name="page" mode="out-in">
          <component :is="Component" />
        </Transition>
      </RouterView>
    </main>

    <MarketingFooter />
  </div>
</template>

<style scoped>
.marketing-layout {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
}

.marketing-layout__main {
  flex: 1;
}

.marketing-layout__main:focus {
  outline: none;
}
</style>
