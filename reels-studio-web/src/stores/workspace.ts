import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import type { WorkspaceDTO } from '@/types/auth'
import { useAuthStore } from './auth'

export const useWorkspaceStore = defineStore('workspace', () => {
  const currentId = ref<number | null>(
    (() => {
      const raw = localStorage.getItem('workspace-id')
      return raw ? Number(raw) : null
    })()
  )

  const current = computed<WorkspaceDTO | null>(() => {
    if (!currentId.value) return null
    const auth = useAuthStore()
    return auth.workspaces.find((w) => w.id === currentId.value) ?? null
  })

  const hasWorkspace = computed(() => !!currentId.value)

  function select(id: number) {
    currentId.value = id
    localStorage.setItem('workspace-id', String(id))
  }

  function clear() {
    currentId.value = null
    localStorage.removeItem('workspace-id')
  }

  return { currentId, current, hasWorkspace, select, clear }
})
