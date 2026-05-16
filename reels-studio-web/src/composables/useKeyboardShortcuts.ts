/**
 * 全局键盘快捷键框架 · UX-02 · TASK-M2-003
 *
 * M2-Sprint1 落地的三个:
 *   ⌘N  新建脚本(ScriptPage 注册)
 *   ⌘K  全局搜索(占位,M2-Sprint2 实装)
 *   ⌘S  保存脚本(M2-004 编辑器里注册)
 *
 * 用法:
 *   useKeyboardShortcuts([
 *     { key: 'n', meta: true, handler: openNewDialog, description: '⌘N 新建脚本' },
 *   ])
 */
import { onMounted, onUnmounted } from 'vue'

export interface ShortcutDef {
  /** 触发的 key(不区分大小写),如 'n' / 'k' / 's' / '?' */
  key: string
  /** 是否需要 ⌘(macOS) / Ctrl(Windows) */
  meta?: boolean
  /** 是否需要 Shift */
  shift?: boolean
  /** 是否在 input/textarea 焦点时也触发(默认 false,input 内不触发) */
  allowInInput?: boolean
  /** 快捷键功能描述(用于速查表,M2-Sprint2 补) */
  description?: string
  handler: () => void
}

export function useKeyboardShortcuts(shortcuts: ShortcutDef[]) {
  function onKeydown(e: KeyboardEvent) {
    const tag = (e.target as HTMLElement)?.tagName ?? ''
    const isInput = tag === 'INPUT' || tag === 'TEXTAREA' || (e.target as HTMLElement)?.isContentEditable

    for (const s of shortcuts) {
      if (e.key.toLowerCase() !== s.key.toLowerCase()) continue
      if (s.meta && !e.metaKey && !e.ctrlKey) continue
      if (!s.meta && (e.metaKey || e.ctrlKey)) continue
      if (s.shift && !e.shiftKey) continue
      if (isInput && !s.allowInInput) continue

      e.preventDefault()
      s.handler()
      break
    }
  }

  onMounted(() => window.addEventListener('keydown', onKeydown))
  onUnmounted(() => window.removeEventListener('keydown', onKeydown))
}
