import { onBeforeUnmount, ref, type Ref } from 'vue'

/** 响应式媒体查询（SSR / 无 matchMedia 环境下始终 false） */
export function useMediaQuery(query: string): Ref<boolean> {
  const matches = ref(false)
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
    return matches
  }
  const mediaQueryList = window.matchMedia(query)
  matches.value = mediaQueryList.matches
  const handleChange = (event: MediaQueryListEvent) => {
    matches.value = event.matches
  }
  mediaQueryList.addEventListener('change', handleChange)
  onBeforeUnmount(() => mediaQueryList.removeEventListener('change', handleChange))
  return matches
}
