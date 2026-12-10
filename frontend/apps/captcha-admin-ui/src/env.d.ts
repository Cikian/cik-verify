/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** 管理面 API 基址，默认 /admin/v1 */
  readonly VITE_ADMIN_API_BASE?: string
  /** 是否启用内置离线 mock（'true' | 'false'） */
  readonly VITE_USE_MOCK?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<Record<string, unknown>, Record<string, unknown>, unknown>
  export default component
}
