import { computed, onBeforeUnmount, ref, type ComputedRef, type Ref } from 'vue'
import { useMutation } from '@tanstack/vue-query'
import dayjs from 'dayjs'

import { updateScript } from '@/api/script'
import type { Shot } from '@/types/script'

export type SaveStatus = 'idle' | 'saving' | 'saved' | 'error'

/**
 * 脚本自动保存 composable · S1 从 ScriptEditorPage 抽出
 *
 * 职责:
 * - 1500ms debounce 把当前 shots + title 推到 PUT /v1/scripts/{id}?autoSave=true
 * - 暴露 saveStatus / lastSavedAt / saveStatusText 给 UI 状态指示
 * - 暴露 triggerNow() 给手动保存快照复用(不 debounce,带 version)
 * - onBeforeUnmount 清定时器
 *
 * 只在 isDraftEditable = true 时真正发请求,否则 scheduleAutoSave 短路。
 */
export function useScriptAutoSave(options: {
  scriptId: ComputedRef<number> | Ref<number>
  currentJson: Ref<object | null> | { value: object | null }
  currentShots: Ref<Shot[]>
  titleInput: Ref<string>
  fallbackTitle: ComputedRef<string>
  isDraftEditable: ComputedRef<boolean>
  debounceMs?: number
  onSaveError?: (isAutoSave: boolean) => void
}) {
  const { scriptId, currentJson, currentShots, titleInput, fallbackTitle, isDraftEditable, onSaveError } = options
  const debounceMs = options.debounceMs ?? 1500

  const saveStatus = ref<SaveStatus>('idle')
  const lastSavedAt = ref<string | null>(null)
  let timer: ReturnType<typeof setTimeout> | null = null

  const saveStatusText = computed(() => {
    if (saveStatus.value === 'saving') return '保存中...'
    if (saveStatus.value === 'error') return '保存失败'
    if (saveStatus.value === 'saved' && lastSavedAt.value) {
      return `已保存 ${dayjs(lastSavedAt.value).format('HH:mm')}`
    }
    return ''
  })

  const { mutate: doSave } = useMutation({
    mutationFn: (payload: Parameters<typeof updateScript>[1]) =>
      updateScript(scriptId.value, payload).then((r) => r.data.data),
    onMutate: () => {
      saveStatus.value = 'saving'
    },
    onSuccess: (data) => {
      saveStatus.value = 'saved'
      lastSavedAt.value = data.savedAt
    },
    onError: (_err, variables) => {
      saveStatus.value = 'error'
      onSaveError?.(variables.autoSave ?? true)
    },
  })

  /** 调度 debounce 自动保存 · 编辑器每次 update 后调用 */
  function schedule() {
    if (!isDraftEditable.value) return
    if (timer) clearTimeout(timer)
    timer = setTimeout(fire, debounceMs)
  }

  /** 真正发请求(内部) */
  function fire() {
    if (!currentJson.value || !isDraftEditable.value) return
    doSave({
      title: titleInput.value || fallbackTitle.value || '',
      shots: currentShots.value,
      autoSave: true,
    })
  }

  /** 立即保存(用于 ⌘S 手动快照,可带 version) */
  function saveNow(extra?: { version?: string; autoSave?: boolean }) {
    if (!isDraftEditable.value) return
    doSave({
      title: titleInput.value || fallbackTitle.value || '',
      shots: currentShots.value,
      autoSave: extra?.autoSave ?? false,
      version: extra?.version,
    })
  }

  /** 外部主动设置状态(比如脚本首次加载完成时置为 saved) */
  function primeFromInitial(updatedAt: string | null) {
    if (updatedAt) {
      saveStatus.value = 'saved'
      lastSavedAt.value = updatedAt
    }
  }

  onBeforeUnmount(() => {
    if (timer) clearTimeout(timer)
  })

  return {
    saveStatus,
    lastSavedAt,
    saveStatusText,
    schedule,
    saveNow,
    primeFromInitial,
  }
}
