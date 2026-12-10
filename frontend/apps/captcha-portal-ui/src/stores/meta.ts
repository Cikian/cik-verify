/**
 * 公开元信息（套餐、验证码类型、服务信息）缓存。
 *
 * 营销首页 / 注册页 / 套餐页共享；接口失败时使用契约兜底数据，
 * 保证在后端未启动或网关异常时营销页仍可正常浏览。
 */
import { readonly, ref } from 'vue'
import { fetchMeta } from '@/api/portal'
import { CAPTCHA_TYPE_FALLBACK, type MetaData, type Plan } from '@/api/types'

/** 契约 §2.1 的体验版套餐（/meta 不可用时的兜底） */
const FALLBACK_TRIAL: Plan = {
  code: 'TRIAL',
  name: '体验版',
  description: '免费体验，适合个人项目验证',
  maxApps: 1,
  allowedTypes: ['SLIDER', 'ROTATE'],
  quotas: { challengePerMinute: 30, verifyPerMinute: 60, challengePerDay: 5000 },
  ticketTtlSeconds: 120,
  current: false,
}

export function fallbackMeta(): MetaData {
  return {
    service: {
      name: 'CikVerify',
      version: '1.0.0',
      supportEmail: 'support@cikian.cn',
      docsPath: '/console/docs',
    },
    captchaTypes: CAPTCHA_TYPE_FALLBACK,
    plans: [FALLBACK_TRIAL],
  }
}

const meta = ref<MetaData>(fallbackMeta())
const loaded = ref(false)
const loading = ref(false)
const usingFallback = ref(true)

let inflight: Promise<MetaData> | null = null

async function loadMeta(force = false): Promise<MetaData> {
  if (loaded.value && !force) return meta.value
  if (inflight) return inflight
  loading.value = true
  inflight = (async () => {
    try {
      const data = await fetchMeta()
      meta.value = data
      usingFallback.value = false
    } catch {
      // 营销页不因元信息请求失败而报错，保留契约兜底
      usingFallback.value = true
    } finally {
      loaded.value = true
      loading.value = false
      inflight = null
    }
    return meta.value
  })()
  return inflight
}

export function useMeta() {
  return {
    meta: readonly(meta),
    loaded: readonly(loaded),
    loading: readonly(loading),
    usingFallback: readonly(usingFallback),
    loadMeta,
    fallbackMeta,
  }
}
