// 字体本地打包（仅 latin 子集；中文回退系统字体），不请求 Google Fonts CDN
import '@fontsource/fira-sans/latin-400.css'
import '@fontsource/fira-sans/latin-500.css'
import '@fontsource/fira-sans/latin-600.css'
import '@fontsource/fira-sans/latin-700.css'
import '@fontsource/fira-code/latin-400.css'
import '@fontsource/fira-code/latin-500.css'
import '@fontsource/fira-code/latin-600.css'
import '@fontsource/fira-code/latin-700.css'
import './styles/tokens.css'
import './styles/base.css'

import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import { setUnauthorizedHandler } from './api/client'
import { logout } from './stores/auth'
import { useOverviewStore } from './stores/overview'
import { pushToast } from './stores/toast'

const app = createApp(App)
app.use(router)

/**
 * 全局 401 拦截：清除 token、重置内存态、回到登录页。
 * 注意：此处不输出任何 token / 请求内容到控制台。
 */
setUnauthorizedHandler(() => {
  logout()
  useOverviewStore().reset()
  const current = router.currentRoute.value
  if (current.name !== 'login') {
    pushToast({
      kind: 'error',
      title: '会话已失效',
      message: '登录会话已过期或服务端拒绝访问，请重新登录。',
    })
    void router.replace({
      name: 'login',
      query: current.fullPath && current.fullPath !== '/' ? { redirect: current.fullPath } : undefined,
    })
  }
})

app.mount('#app')
