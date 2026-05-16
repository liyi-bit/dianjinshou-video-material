import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import type { LibraryDTO } from '@/types/library'
import * as libraryApi from '@/api/library'
import { useWorkspaceStore } from './workspace'

const CURRENT_LIBRARY_KEY = 'reels-current-library-id'

export const useLibraryStore = defineStore('library', () => {
  const libraries = ref<LibraryDTO[]>([])
  const loading = ref(false)
  const error = ref<string | null>(null)
  const currentLibraryId = ref<number | null>(
    (() => {
      const raw = localStorage.getItem(CURRENT_LIBRARY_KEY)
      return raw ? Number(raw) : null
    })()
  )

  const currentLibrary = computed<LibraryDTO | null>(() => {
    if (!currentLibraryId.value) return null
    return libraries.value.find((l) => l.id === currentLibraryId.value) ?? null
  })

  const hasLibrary = computed(() => !!currentLibraryId.value)

  function persistCurrent(id: number | null) {
    currentLibraryId.value = id
    if (id == null) localStorage.removeItem(CURRENT_LIBRARY_KEY)
    else localStorage.setItem(CURRENT_LIBRARY_KEY, String(id))
  }

  function select(id: number) {
    persistCurrent(id)
  }

  async function fetchAll() {
    loading.value = true
    error.value = null
    try {
      const res = await libraryApi.listLibraries()
      libraries.value = res.data.data ?? []
      // F2:首次加载或当前选中已不在列表中时,自动落到第一个
      const stillValid = libraries.value.some((l) => l.id === currentLibraryId.value)
      if (!stillValid) {
        persistCurrent(libraries.value[0]?.id ?? null)
      }
      return libraries.value
    } catch (e) {
      error.value = e instanceof Error ? e.message : '加载素材库失败'
      libraries.value = []
      throw e
    } finally {
      loading.value = false
    }
  }

  async function create(payload: Parameters<typeof libraryApi.createLibrary>[0]) {
    const res = await libraryApi.createLibrary(payload)
    const created = res.data.data
    libraries.value = [...libraries.value, created]
    persistCurrent(created.id)
    return created
  }

  async function remove(id: number) {
    await libraryApi.deleteLibrary(id)
    libraries.value = libraries.value.filter((l) => l.id !== id)
    if (currentLibraryId.value === id) {
      persistCurrent(libraries.value[0]?.id ?? null)
    }
  }

  function reset() {
    libraries.value = []
    persistCurrent(null)
  }

  // 工作区切换时由调用方触发 reset + fetchAll
  function onWorkspaceChanged() {
    const ws = useWorkspaceStore()
    if (!ws.hasWorkspace) {
      reset()
      return Promise.resolve([])
    }
    persistCurrent(null)
    return fetchAll()
  }

  return {
    libraries,
    loading,
    error,
    currentLibraryId,
    currentLibrary,
    hasLibrary,
    select,
    fetchAll,
    create,
    remove,
    reset,
    onWorkspaceChanged,
  }
})
