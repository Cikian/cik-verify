import { onBeforeUnmount, ref } from 'vue'

/**
 * 倒计时（秒）。用于邮箱验证码重发。
 * `start(seconds)` 会重置并开始；组件卸载时自动清理定时器。
 */
export function useCountdown() {
  const remaining = ref(0)
  let timer: ReturnType<typeof setInterval> | null = null

  function stop(): void {
    if (timer) clearInterval(timer)
    timer = null
  }

  function start(seconds: number): void {
    stop()
    remaining.value = Math.max(0, Math.trunc(seconds))
    if (remaining.value <= 0) return
    timer = setInterval(() => {
      remaining.value = Math.max(0, remaining.value - 1)
      if (remaining.value <= 0) stop()
    }, 1000)
  }

  onBeforeUnmount(stop)

  return { remaining, start, stop }
}
