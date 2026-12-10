import { createRouter, createWebHistory } from 'vue-router'
import AuthLayout from '@/layouts/AuthLayout.vue'
import ConsoleLayout from '@/layouts/ConsoleLayout.vue'
import MarketingLayout from '@/layouts/MarketingLayout.vue'
import { useSession } from '@/stores/session'
import { pushToast } from '@/stores/toast'

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    requiresAuth?: boolean
    /** 仅未登录可访问（登录/注册/找回密码） */
    guestOnly?: boolean
  }
}

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/',
      component: MarketingLayout,
      children: [
        {
          path: '',
          name: 'home',
          component: () => import('@/views/HomeView.vue'),
          meta: { title: '行为验证码 SaaS' },
        },
        {
          path: 'terms',
          name: 'terms',
          component: () => import('@/views/TermsView.vue'),
          meta: { title: '用户协议' },
        },
        {
          path: 'privacy',
          name: 'privacy',
          component: () => import('@/views/PrivacyView.vue'),
          meta: { title: '隐私政策' },
        },
      ],
    },
    {
      path: '/',
      component: AuthLayout,
      children: [
        {
          path: 'register',
          name: 'register',
          component: () => import('@/views/RegisterView.vue'),
          meta: { title: '注册', guestOnly: true },
        },
        {
          path: 'login',
          name: 'login',
          component: () => import('@/views/LoginView.vue'),
          meta: { title: '登录', guestOnly: true },
        },
        {
          path: 'forgot-password',
          name: 'forgot-password',
          component: () => import('@/views/ForgotPasswordView.vue'),
          meta: { title: '找回密码', guestOnly: true },
        },
      ],
    },
    {
      path: '/console',
      component: ConsoleLayout,
      meta: { requiresAuth: true },
      children: [
        {
          path: '',
          name: 'overview',
          component: () => import('@/views/console/OverviewView.vue'),
          meta: { title: '概览', requiresAuth: true },
        },
        {
          path: 'apps',
          name: 'apps',
          component: () => import('@/views/console/AppsView.vue'),
          meta: { title: '应用管理', requiresAuth: true },
        },
        {
          path: 'usage',
          name: 'usage',
          component: () => import('@/views/console/UsageView.vue'),
          meta: { title: '用量统计', requiresAuth: true },
        },
        {
          path: 'docs',
          name: 'docs',
          component: () => import('@/views/console/DocsView.vue'),
          meta: { title: '接入文档', requiresAuth: true },
        },
        {
          path: 'account',
          name: 'account',
          component: () => import('@/views/console/AccountView.vue'),
          meta: { title: '账户设置', requiresAuth: true },
        },
        {
          path: 'plan',
          name: 'plan',
          component: () => import('@/views/console/PlanView.vue'),
          meta: { title: '套餐与升级', requiresAuth: true },
        },
      ],
    },
    {
      path: '/:pathMatch(.*)*',
      name: 'not-found',
      component: () => import('@/views/NotFoundView.vue'),
      meta: { title: '页面不存在' },
    },
  ],
  scrollBehavior(to, _from, savedPosition) {
    if (savedPosition) return savedPosition
    if (to.hash) {
      return { el: to.hash, top: 88, behavior: 'smooth' }
    }
    return { top: 0 }
  },
})

router.beforeEach(async (to) => {
  const { ensureSession } = useSession()

  if (to.meta.requiresAuth) {
    try {
      const authenticated = await ensureSession()
      if (!authenticated) {
        return {
          name: 'login',
          query: to.fullPath && to.fullPath !== '/console' ? { redirect: to.fullPath } : undefined,
        }
      }
    } catch {
      pushToast({
        kind: 'error',
        title: '无法连接服务端',
        message: '登录态校验失败，请检查网络或稍后重试。',
      })
      return {
        name: 'login',
        query: to.fullPath && to.fullPath !== '/console' ? { redirect: to.fullPath } : undefined,
      }
    }
  }

  if (to.meta.guestOnly) {
    try {
      const authenticated = await ensureSession()
      if (authenticated) return { name: 'overview' }
    } catch {
      // 后端不可达时仍允许停留在登录/注册页
    }
  }

  return true
})

router.afterEach((to) => {
  const title = typeof to.meta.title === 'string' ? to.meta.title : ''
  if (!title || title === '行为验证码 SaaS') {
    document.title = 'CikVerify · 行为验证码 SaaS'
  } else {
    document.title = `${title} · CikVerify`
  }
})

export default router
