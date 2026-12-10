import { onBeforeUnmount, ref, useId, watch, type Ref } from 'vue'
import { lockScroll, unlockScroll } from '@/utils/scrollLock'

const FOCUSABLE_SELECTOR = [
  'a[href]',
  'button:not([disabled])',
  'input:not([disabled])',
  'select:not([disabled])',
  'textarea:not([disabled])',
  '[tabindex]:not([tabindex="-1"])',
].join(',')

/**
 * 通用弹窗：Teleport + 焦点陷阱 + Esc 关闭 + 关闭后焦点归还。
 * 对应设计规范：模态内焦点可见、焦点不被遮挡、可键盘操作。
 */
export function useModal(open: Ref<boolean>, closable: () => boolean, close: () => void) {
  const panel = ref<HTMLElement | null>(null)
  const uid = useId()
  const titleId = `dialog-title-${uid}`
  const descriptionId = `dialog-desc-${uid}`
  let previousFocus: HTMLElement | null = null
  let attached = false
  let scrollLocked = false

  function focusables(): HTMLElement[] {
    const root = panel.value
    if (!root) return []
    return Array.from(root.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR)).filter(
      (element) => !element.hasAttribute('disabled') && element.getAttribute('aria-hidden') !== 'true',
    )
  }

  function onKeydown(event: KeyboardEvent): void {
    if (!open.value) return
    if (event.key === 'Escape') {
      if (closable()) {
        event.preventDefault()
        event.stopPropagation()
        close()
      }
      return
    }
    if (event.key !== 'Tab') return
    const list = focusables()
    if (list.length === 0) {
      event.preventDefault()
      panel.value?.focus()
      return
    }
    const first = list[0]
    const last = list[list.length - 1]
    const active = document.activeElement
    const inside = panel.value?.contains(active ?? null) ?? false
    if (event.shiftKey) {
      if (!inside || active === first) {
        event.preventDefault()
        last.focus()
      }
    } else if (!inside || active === last) {
      event.preventDefault()
      first.focus()
    }
  }

  function activate(): void {
    previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null
    lockScroll()
    scrollLocked = true
    if (!attached) {
      window.addEventListener('keydown', onKeydown, true)
      attached = true
    }
    void Promise.resolve().then(() => {
      const preferred = panel.value?.querySelector<HTMLElement>('[data-autofocus]')
      const target = preferred ?? focusables()[0] ?? panel.value
      target?.focus()
    })
  }

  function deactivate(): void {
    if (scrollLocked) {
      unlockScroll()
      scrollLocked = false
    }
    if (attached) {
      window.removeEventListener('keydown', onKeydown, true)
      attached = false
    }
    const target = previousFocus
    previousFocus = null
    if (target && document.contains(target)) {
      // 等 DOM 更新后再归还焦点，避免被 v-if 移除的元素抢走
      requestAnimationFrame(() => target.focus())
    }
  }

  watch(
    open,
    (isOpen) => {
      if (isOpen) activate()
      else deactivate()
    },
    { immediate: true, flush: 'post' },
  )

  onBeforeUnmount(deactivate)

  return { panel, titleId, descriptionId, onKeydown }
}
