import { nextTick, onActivated, onDeactivated } from 'vue'

/**
 * 在 keep-alive 缓存的列表页中保存/还原 .al-main 的滚动位置。
 * 只需在组件顶层调用一次，无需传参。
 */
export function useScrollRestore() {
  let savedTop = 0

  function getScroller(): HTMLElement | null {
    return document.querySelector<HTMLElement>('.al-main')
  }

  onDeactivated(() => {
    savedTop = getScroller()?.scrollTop ?? 0
  })

  onActivated(() => {
    nextTick(() => {
      const el = getScroller()
      if (el) el.scrollTop = savedTop
    })
  })
}
