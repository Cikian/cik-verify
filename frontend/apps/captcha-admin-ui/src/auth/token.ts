/**
 * 管理端会话信息的唯一存储位置：sessionStorage。
 * 安全约束（docs/接口文档/管理接口文档-v1.md §4）：
 *  - 会话 token 仅存 sessionStorage，关闭标签页即失效；
 *  - 禁止写入 URL / localStorage / 日志 / 异常信息。
 *  - 用户名仅用于界面展示，同样只存 sessionStorage。
 */

const TOKEN_KEY = 'captcha-admin.token'
const USERNAME_KEY = 'captcha-admin.username'

let memoryToken: string | null = null
let memoryUsername: string | null = null

function getStorage(): Storage | null {
  try {
    return window.sessionStorage
  } catch {
    // 某些隐私模式会直接抛异常，退化为内存态（刷新页面即失效）
    return null
  }
}

export function readToken(): string {
  const storage = getStorage()
  if (!storage) return memoryToken ?? ''
  try {
    return storage.getItem(TOKEN_KEY) ?? ''
  } catch {
    return memoryToken ?? ''
  }
}

export function saveToken(token: string): void {
  memoryToken = token
  const storage = getStorage()
  if (!storage) return
  try {
    storage.setItem(TOKEN_KEY, token)
  } catch {
    // 忽略写入失败：仅保留内存态
  }
}

export function readUsername(): string {
  const storage = getStorage()
  if (!storage) return memoryUsername ?? ''
  try {
    return storage.getItem(USERNAME_KEY) ?? ''
  } catch {
    return memoryUsername ?? ''
  }
}

export function saveUsername(username: string): void {
  memoryUsername = username
  const storage = getStorage()
  if (!storage) return
  try {
    storage.setItem(USERNAME_KEY, username)
  } catch {
    // 忽略写入失败：仅保留内存态
  }
}

export function clearToken(): void {
  memoryToken = null
  memoryUsername = null
  const storage = getStorage()
  if (!storage) return
  try {
    storage.removeItem(TOKEN_KEY)
    storage.removeItem(USERNAME_KEY)
  } catch {
    // 忽略清理失败
  }
}

export function hasToken(): boolean {
  return readToken().length > 0
}
