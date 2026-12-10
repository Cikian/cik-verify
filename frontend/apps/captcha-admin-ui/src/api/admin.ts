/**
 * 管理接口门面：按 docs/接口文档/管理接口文档-v1.md 与已实现的服务端管理接口一一对应。
 *  - 未启用 mock 时走 client.request / uploadForm（真实管理端口 / Nginx 同源反代）；
 *  - 启用 mock 时走内置契约模拟数据，便于无后端演示。
 */
import { fetchBlob, isMockEnabled, request, uploadForm, uploadFormWithProgress } from './client'
import type { UploadProgress } from './client'
import { mockApi } from './mock'
import type {
  AdminApp,
  AdminLoginResult,
  AdminSessionInfo,
  AdminUser,
  AppPayload,
  AppToggleResult,
  AuditItem,
  AuditListQuery,
  BatchUploadInput,
  BatchUploadResult,
  CreateAppPayload,
  CreateAppResult,
  CreatePlanPayload,
  OverviewData,
  PageResult,
  Plan,
  PlanPayload,
  PlanUpdateResult,
  ReloadResult,
  ResourceItem,
  ResourceSettings,
  ResourceUploadInput,
  RotateSecretResult,
  UsageResult,
  UserDetailResult,
  UserListQuery,
  UserPlanResult,
} from './types'

const mock = isMockEnabled()

function encodeAppId(appId: string): string {
  return encodeURIComponent(appId)
}

/** 把查询参数序列化为 ?a=1&b=2（跳过 undefined / 空字符串） */
function buildQuery(params: Record<string, string | number | undefined>): string {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value === undefined || value === '') continue
    search.set(key, String(value))
  }
  const query = search.toString()
  return query ? `?${query}` : ''
}

export const adminApi = {
  /** POST /auth/login：管理端用户名密码登录，返回一次性会话 token */
  async login(username: string, password: string): Promise<AdminLoginResult> {
    if (mock) return mockApi.login(username, password)
    return request<AdminLoginResult>({
      method: 'POST',
      path: '/auth/login',
      body: { username, password },
    })
  },

  /** POST /auth/logout：服务端销毁当前会话 token */
  async logout(): Promise<boolean> {
    if (mock) return mockApi.logout()
    return request<boolean>({ method: 'POST', path: '/auth/logout' })
  },

  /** GET /auth/me：当前登录账号信息 */
  async session(): Promise<AdminSessionInfo> {
    if (mock) return mockApi.session()
    return request<AdminSessionInfo>({ method: 'GET', path: '/auth/me' })
  },

  /** 登录校验：GET /overview（token 仅用于本次请求，不写入存储） */
  async overview(tokenOverride?: string): Promise<OverviewData> {
    if (mock) return mockApi.overview(tokenOverride)
    return request<OverviewData>({ method: 'GET', path: '/overview', tokenOverride })
  },

  /** GET /apps */
  async listApps(): Promise<AdminApp[]> {
    if (mock) return mockApi.listApps()
    return request<AdminApp[]>({ method: 'GET', path: '/apps' })
  },

  /** GET /apps/{appId}：应用详情 */
  async getApp(appId: string): Promise<AdminApp> {
    if (mock) return mockApi.getApp(appId)
    return request<AdminApp>({ method: 'GET', path: `/apps/${encodeAppId(appId)}` })
  },

  /** POST /apps：创建应用，响应含一次性初始 secret */
  async createApp(payload: CreateAppPayload): Promise<CreateAppResult> {
    if (mock) return mockApi.createApp(payload)
    return request<CreateAppResult>({ method: 'POST', path: '/apps', body: payload })
  },

  /** PUT /apps/{appId}：更新应用（appId 不可改，请求体不含 appId） */
  async updateApp(appId: string, payload: AppPayload): Promise<AdminApp> {
    if (mock) return mockApi.updateApp(appId, payload)
    return request<AdminApp>({
      method: 'PUT',
      path: `/apps/${encodeAppId(appId)}`,
      body: payload,
    })
  },

  /** DELETE /apps/{appId} */
  async deleteApp(appId: string): Promise<boolean> {
    if (mock) return mockApi.deleteApp(appId)
    return request<boolean>({ method: 'DELETE', path: `/apps/${encodeAppId(appId)}` })
  },

  /** POST /apps/{appId}/enable */
  async enableApp(appId: string): Promise<AppToggleResult> {
    if (mock) return mockApi.setEnabled(appId, true)
    return request<AppToggleResult>({
      method: 'POST',
      path: `/apps/${encodeAppId(appId)}/enable`,
    })
  },

  /** POST /apps/{appId}/disable */
  async disableApp(appId: string): Promise<AppToggleResult> {
    if (mock) return mockApi.setEnabled(appId, false)
    return request<AppToggleResult>({
      method: 'POST',
      path: `/apps/${encodeAppId(appId)}/disable`,
    })
  },

  /** POST /apps/{appId}/rotate-secret（secret 仅此一次返回） */
  async rotateSecret(appId: string): Promise<RotateSecretResult> {
    if (mock) return mockApi.rotateSecret(appId)
    return request<RotateSecretResult>({
      method: 'POST',
      path: `/apps/${encodeAppId(appId)}/rotate-secret`,
    })
  },

  /** GET /apps/{appId}/usage?from=YYYY-MM-DD&to=YYYY-MM-DD */
  async usage(appId: string, from: string, to: string): Promise<UsageResult> {
    if (mock) return mockApi.usage(appId, from, to)
    const query = `?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`
    return request<UsageResult>({
      method: 'GET',
      path: `/apps/${encodeAppId(appId)}/usage${query}`,
    })
  },

  /** POST /reload：原子重载应用配置（MySQL → 内存注册表） */
  async reload(): Promise<ReloadResult> {
    if (mock) return mockApi.reload()
    return request<ReloadResult>({ method: 'POST', path: '/reload' })
  },

  /* ------------------------------ 资源管理 ------------------------------ */

  /** GET /resources?captchaType=SLIDER（不传则返回全部） */
  async listResources(captchaType?: string): Promise<ResourceItem[]> {
    if (mock) return mockApi.listResources(captchaType)
    const query = captchaType ? `?captchaType=${encodeURIComponent(captchaType)}` : ''
    return request<ResourceItem[]>({ method: 'GET', path: `/resources${query}` })
  },

  /**
   * POST /resources（multipart/form-data：file、captchaType、storageType、tag）
   * OSS 未配置时服务端会返回业务码 403 + 中文原因，由统一错误层展示。
   */
  async uploadResource(input: ResourceUploadInput): Promise<ResourceItem> {
    if (mock) return mockApi.uploadResource(input)
    const form = new FormData()
    form.append('file', input.file, input.file.name)
    form.append('captchaType', input.captchaType)
    form.append('storageType', input.storageType)
    form.append('tag', input.tag)
    return uploadForm<ResourceItem>('/resources', form)
  },

  /** POST /resources/{id}/enable */
  async enableResource(id: number): Promise<ResourceItem> {
    if (mock) return mockApi.setResourceEnabled(id, true)
    return request<ResourceItem>({ method: 'POST', path: `/resources/${id}/enable` })
  },

  /** POST /resources/{id}/disable */
  async disableResource(id: number): Promise<ResourceItem> {
    if (mock) return mockApi.setResourceEnabled(id, false)
    return request<ResourceItem>({ method: 'POST', path: `/resources/${id}/disable` })
  },

  /** DELETE /resources/{id} */
  async deleteResource(id: number): Promise<boolean> {
    if (mock) return mockApi.deleteResource(id)
    return request<boolean>({ method: 'DELETE', path: `/resources/${id}` })
  },

  /**
   * GET /resources/{id}/content：图片二进制（LOCAL/CLASSPATH）
   * OSS 资源直接使用 publicUrl，不调用本接口。
   */
  async resourceContent(id: number): Promise<Blob> {
    if (mock) return mockApi.resourceContent(id)
    return fetchBlob(`/resources/${id}/content`)
  },

  /** GET /resources/settings：资源全局设置（OSS 缩略图后缀） */
  async getResourceSettings(): Promise<ResourceSettings> {
    if (mock) return mockApi.getResourceSettings()
    return request<ResourceSettings>({ method: 'GET', path: '/resources/settings' })
  },

  /** PUT /resources/settings：保存后服务端重新加载资源池 */
  async updateResourceSettings(settings: ResourceSettings): Promise<ResourceSettings> {
    if (mock) return mockApi.updateResourceSettings(settings)
    return request<ResourceSettings>({
      method: 'PUT',
      path: '/resources/settings',
      body: settings,
    })
  },

  /**
   * POST /resources/batch（multipart/form-data，files 可重复）
   * 逐文件返回结果；onProgress 为整批上传字节进度（XMLHttpRequest 上传阶段）。
   */
  async uploadResourcesBatch(
    input: BatchUploadInput,
    onProgress?: (progress: UploadProgress) => void,
  ): Promise<BatchUploadResult> {
    if (mock) return mockApi.uploadResourcesBatch(input, onProgress)
    const form = new FormData()
    for (const file of input.files) form.append('files', file, file.name)
    form.append('captchaType', input.captchaType)
    form.append('storageType', input.storageType)
    form.append('tag', input.tag)
    return uploadFormWithProgress<BatchUploadResult>('/resources/batch', form, onProgress)
  },

  /* ------------------------------ 客户用户 ------------------------------ */

  /** GET /users?keyword=&planCode=&status=&page=&size= */
  async listUsers(query: UserListQuery): Promise<PageResult<AdminUser>> {
    if (mock) return mockApi.listUsers(query)
    return request<PageResult<AdminUser>>({
      method: 'GET',
      path: `/users${buildQuery({
        keyword: query.keyword,
        planCode: query.planCode,
        status: query.status,
        page: query.page,
        size: query.size,
      })}`,
    })
  },

  /** GET /users/{id}：用户信息 + 应用列表 */
  async getUser(id: number): Promise<UserDetailResult> {
    if (mock) return mockApi.getUser(id)
    return request<UserDetailResult>({ method: 'GET', path: `/users/${id}` })
  },

  /** POST /users/{id}/enable：启用客户账号 */
  async enableUser(id: number): Promise<AdminUser> {
    if (mock) return mockApi.setUserEnabled(id, true)
    return request<AdminUser>({ method: 'POST', path: `/users/${id}/enable` })
  },

  /** POST /users/{id}/disable：禁用客户账号（不影响其应用接入） */
  async disableUser(id: number): Promise<AdminUser> {
    if (mock) return mockApi.setUserEnabled(id, false)
    return request<AdminUser>({ method: 'POST', path: `/users/${id}/disable` })
  },

  /** PUT /users/{id}/plan：切换套餐并同步该用户自助应用配置 */
  async updateUserPlan(id: number, planCode: string): Promise<UserPlanResult> {
    if (mock) return mockApi.updateUserPlan(id, planCode)
    return request<UserPlanResult>({
      method: 'PUT',
      path: `/users/${id}/plan`,
      body: { planCode },
    })
  },

  /* ------------------------------ 套餐管理 ------------------------------ */

  /** GET /plans：套餐数组（含 userCount / appCount） */
  async listPlans(): Promise<Plan[]> {
    if (mock) return mockApi.listPlans()
    return request<Plan[]>({ method: 'GET', path: '/plans' })
  },

  /** POST /plans：创建套餐 */
  async createPlan(payload: CreatePlanPayload): Promise<Plan> {
    if (mock) return mockApi.createPlan(payload)
    return request<Plan>({ method: 'POST', path: '/plans', body: payload })
  },

  /** PUT /plans/{code}：更新套餐并同步该套餐下用户的自助应用 */
  async updatePlan(code: string, payload: PlanPayload): Promise<PlanUpdateResult> {
    if (mock) return mockApi.updatePlan(code, payload)
    return request<PlanUpdateResult>({
      method: 'PUT',
      path: `/plans/${encodeURIComponent(code)}`,
      body: payload,
    })
  },

  /** DELETE /plans/{code}：仅在无用户、无应用引用时允许，内置套餐禁止删除 */
  async deletePlan(code: string): Promise<boolean> {
    if (mock) return mockApi.deletePlan(code)
    return request<boolean>({ method: 'DELETE', path: `/plans/${encodeURIComponent(code)}` })
  },

  /** POST /plans/{code}/enable */
  async enablePlan(code: string): Promise<Plan> {
    if (mock) return mockApi.setPlanEnabled(code, true)
    return request<Plan>({ method: 'POST', path: `/plans/${encodeURIComponent(code)}/enable` })
  },

  /** POST /plans/{code}/disable（内置 TRIAL 不允许停用） */
  async disablePlan(code: string): Promise<Plan> {
    if (mock) return mockApi.setPlanEnabled(code, false)
    return request<Plan>({ method: 'POST', path: `/plans/${encodeURIComponent(code)}/disable` })
  },

  /* ------------------------------ 操作审计 ------------------------------ */

  /** GET /audit?action=&keyword=&from=&to=&page=&size= */
  async listAudit(query: AuditListQuery): Promise<PageResult<AuditItem>> {
    if (mock) return mockApi.listAudit(query)
    return request<PageResult<AuditItem>>({
      method: 'GET',
      path: `/audit${buildQuery({
        action: query.action,
        keyword: query.keyword,
        from: query.from,
        to: query.to,
        page: query.page,
        size: query.size,
      })}`,
    })
  },
}
