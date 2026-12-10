import { ref, type Ref } from 'vue'

export type ThemeMode = 'light' | 'dark'

const THEME_KEY = 'captcha-admin.theme'

function readInitialTheme(): ThemeMode {
  // 需求：浅色必须完整可用，因此默认浅色；用户显式切换后记住偏好
  try {
    const stored = window.localStorage.getItem(THEME_KEY)
    if (stored === 'dark' || stored === 'light') return stored
  } catch {
    // 忽略隐私模式下的 localStorage 异常
  }
  return 'light'
}

const theme: Ref<ThemeMode> = ref(readInitialTheme())

function applyTheme(mode: ThemeMode): void {
  if (typeof document === 'undefined') return
  document.documentElement.dataset.theme = mode
  document.documentElement.style.colorScheme = mode
}

applyTheme(theme.value)

export function setTheme(mode: ThemeMode): void {
  theme.value = mode
  applyTheme(mode)
  try {
    window.localStorage.setItem(THEME_KEY, mode)
  } catch {
    // 忽略持久化失败
  }
}

export function toggleTheme(): void {
  setTheme(theme.value === 'light' ? 'dark' : 'light')
}

export function useTheme() {
  return { theme, setTheme, toggleTheme }
}
