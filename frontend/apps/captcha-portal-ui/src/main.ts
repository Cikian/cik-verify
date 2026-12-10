// 字体本地打包（仅 latin 子集；中文回退系统字体），不请求 Google Fonts CDN
import '@fontsource/fira-sans/latin-400.css'
import '@fontsource/fira-sans/latin-500.css'
import '@fontsource/fira-sans/latin-600.css'
import '@fontsource/fira-sans/latin-700.css'
import '@fontsource/fira-code/latin-400.css'
import '@fontsource/fira-code/latin-500.css'
import '@fontsource/fira-code/latin-600.css'
import './styles/tokens.css'
import './styles/base.css'

import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import { setUnauthorizedHandler } from './api/client'
import { useSession } from './stores/session'
import { pushToast } from './stores/toast'

const app = createApp(App)
app.use(router)

/**
 * 全局 401 拦截：清除内存会话并回到登录页。
 * 只在需要登录的页面提示，公开页（登录态探测）不打扰用户。
 */
setUnauthorizedHandler(() => {
  const { clearSession } = useSession()
  clearSession()
  const current = router.currentRoute.value
  if (!current.meta.requiresAuth) return
  pushToast({
    kind: 'warning',
    title: '登录已失效',
    message: '会话已过期，请重新登录后继续操作。',
  })
  void router.replace({
    name: 'login',
    query: current.fullPath && current.fullPath !== '/console' ? { redirect: current.fullPath } : undefined,
  })
})

app.mount('#app')
