import { useKeyboardShortcuts, type ShortcutDef } from '@/composables/useKeyboardShortcuts'

/**
 * 脚本编辑器快捷键集合 · S1 抽出 + 为 S4 做预埋
 *
 * 当前只挂 ⌘S(手动保存快照)。S4 会加:
 * - ⌘.    切换焦点模式
 * - ⌘⇧T  切换提词器模式
 *
 * 把所有快捷键集中在一个 hook 里,避免散落在 ScriptEditorPage 里越加越乱。
 */
export function useScriptShortcuts(handlers: {
  /** ⌘S · 手动保存版本快照 */
  onManualSave: () => void
  /** ⌘. · 切换焦点模式(S4) */
  onToggleFocus?: () => void
  /** ⌘⇧T · 切换提词器模式(S4) */
  onToggleTeleprompter?: () => void
}) {
  const shortcuts: ShortcutDef[] = [
    {
      key: 's',
      meta: true,
      allowInInput: true,
      handler: handlers.onManualSave,
      description: '⌘S 保存版本快照',
    },
  ]

  if (handlers.onToggleFocus) {
    shortcuts.push({
      key: '.',
      meta: true,
      allowInInput: true,
      handler: handlers.onToggleFocus,
      description: '⌘. 切换焦点模式',
    })
  }

  if (handlers.onToggleTeleprompter) {
    shortcuts.push({
      key: 't',
      meta: true,
      shift: true,
      allowInInput: true,
      handler: handlers.onToggleTeleprompter,
      description: '⌘⇧T 切换提词器',
    })
  }

  useKeyboardShortcuts(shortcuts)
}
