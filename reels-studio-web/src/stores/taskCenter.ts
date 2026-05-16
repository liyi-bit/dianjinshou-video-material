import { defineStore } from 'pinia'
import { ref } from 'vue'

/**
 * V28 · 任务中心弹窗的全局开关 + 当前 tab。
 *
 * 任意页面触发了 AI 解析 / 口播稿 / 爆款解析 / 采集任务后,
 * 调用 `taskCenter.open('ai' | 'transcript' | 'hotspot' | 'capture')`
 * 即可弹出 AiParseDialog 并自动切到对应 tab。
 */
export type TaskCenterTab = 'capture' | 'ai' | 'transcript' | 'hotspot' | 'all' | 'script-gen'

export const useTaskCenterStore = defineStore('taskCenter', () => {
  const isOpen = ref(false)
  const tab = ref<TaskCenterTab>('capture')

  function open(target: TaskCenterTab = 'all') {
    tab.value = target
    isOpen.value = true
  }

  function close() {
    isOpen.value = false
  }

  function setOpen(v: boolean) {
    isOpen.value = v
  }

  return { isOpen, tab, open, close, setOpen }
})
