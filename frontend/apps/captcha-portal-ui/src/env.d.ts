/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** 门户 API 基址，默认 /portal/v1 */
  readonly VITE_PORTAL_API_BASE?: string
  /** 是否启用内置离线 mock（'true' | 'false'） */
  readonly VITE_USE_MOCK?: string
  /** 仅 Vite dev server / preview 使用的代理目标 */
  readonly VITE_PORTAL_PROXY_TARGET?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<Record<string, unknown>, Record<string, unknown>, unknown>
  export default component
}
