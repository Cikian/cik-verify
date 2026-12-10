import { ref, type Ref } from 'vue'
import {
  clearToken,
  hasToken,
  readToken,
  readUsername,
  saveToken,
  saveUsername,
} from '@/auth/token'

/** 会话是否已通过本地 token 校验（真正校验由 GET /overview 完成） */
const authenticated: Ref<boolean> = ref(hasToken())
/** 当前登录账号（仅用于界面展示） */
const adminName: Ref<string> = ref(readUsername())

export function login(token: string, username = ''): void {
  saveToken(token)
  saveUsername(username)
  adminName.value = username
  authenticated.value = true
}

export function logout(): void {
  clearToken()
  adminName.value = ''
  authenticated.value = false
}

export function getSessionToken(): string {
  return readToken()
}

export function useAuth() {
  return { authenticated, adminName, login, logout }
}
