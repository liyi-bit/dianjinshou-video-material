import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import type { AssetViewMode, AssetQuickFilter, AssetSortField, AssetSortOrder } from '@/types/asset'

const VIEW_MODE_KEY = 'reels-asset-view-mode'

export const useAssetStore = defineStore('asset', () => {
  const viewMode = ref<AssetViewMode>(
    (localStorage.getItem(VIEW_MODE_KEY) as AssetViewMode | null) ?? 'grid'
  )
  const currentFolderId = ref<number | null>(null)
  const quickFilter = ref<AssetQuickFilter>('all')
  const tagFilter = ref<string[]>([])
  const keyword = ref<string>('')
  const sortField = ref<AssetSortField>('createdAt')
  const sortOrder = ref<AssetSortOrder>('desc')
  const selectedIds = ref<Set<number>>(new Set())
  const activeAssetId = ref<number | null>(null)

  const sort = computed<`${AssetSortField}:${AssetSortOrder}`>(
    () => `${sortField.value}:${sortOrder.value}`
  )
  const selectionCount = computed(() => selectedIds.value.size)
  const hasSelection = computed(() => selectedIds.value.size > 0)

  function setViewMode(mode: AssetViewMode) {
    viewMode.value = mode
    localStorage.setItem(VIEW_MODE_KEY, mode)
  }

  function setFolder(id: number | null) {
    currentFolderId.value = id
    clearSelection()
  }

  function setQuickFilter(f: AssetQuickFilter) {
    const prev = quickFilter.value
    quickFilter.value = f
    if (f === 'trash') {
      // 进入回收站：清空其他所有筛选条件
      tagFilter.value = []
      keyword.value = ''
    } else if (prev === 'trash') {
      // 退出回收站：清空关键词，保持标签筛选
      keyword.value = ''
    } else if (f === 'untagged' && tagFilter.value.length > 0) {
      // 「未标签」与具体标签筛选互斥
      tagFilter.value = []
    }
    clearSelection()
  }

  function setTagFilter(tags: string[]) {
    tagFilter.value = [...tags]
    // 反向互斥：选了具体标签时退出「未标签」和「回收站」
    if (tagFilter.value.length > 0) {
      if (quickFilter.value === 'untagged' || quickFilter.value === 'trash') {
        quickFilter.value = 'all'
      }
    }
    clearSelection()
  }

  function toggleTag(tag: string) {
    const next = new Set(tagFilter.value)
    if (next.has(tag)) next.delete(tag)
    else next.add(tag)
    tagFilter.value = [...next]
    if (tagFilter.value.length > 0) {
      if (quickFilter.value === 'untagged' || quickFilter.value === 'trash') {
        quickFilter.value = 'all'
      }
    }
    clearSelection()
  }

  function setKeyword(kw: string) {
    keyword.value = kw
    // 输入关键词时退出回收站模式
    if (kw.trim().length > 0 && quickFilter.value === 'trash') {
      quickFilter.value = 'all'
    }
    clearSelection()
  }

  const hasActiveFilters = computed(
    () =>
      currentFolderId.value != null ||
      quickFilter.value !== 'all' ||
      tagFilter.value.length > 0 ||
      keyword.value.trim().length > 0
  )

  function resetAllFilters() {
    currentFolderId.value = null
    quickFilter.value = 'all'
    tagFilter.value = []
    keyword.value = ''
    clearSelection()
  }

  function setSort(field: AssetSortField, order: AssetSortOrder) {
    sortField.value = field
    sortOrder.value = order
  }

  function toggleSelect(id: number) {
    const next = new Set(selectedIds.value)
    if (next.has(id)) next.delete(id)
    else next.add(id)
    selectedIds.value = next
  }

  function setActiveAsset(id: number | null) {
    activeAssetId.value = id
    if (id != null && !selectedIds.value.has(id)) {
      const next = new Set(selectedIds.value)
      next.add(id)
      selectedIds.value = next
    }
  }

  function clearSelection() {
    if (selectedIds.value.size > 0) selectedIds.value = new Set()
    activeAssetId.value = null
  }

  function selectAll(ids: number[]) {
    selectedIds.value = new Set(ids)
  }

  // 切素材库时,F2 要求清掉所有局部状态
  function onLibraryChanged() {
    currentFolderId.value = null
    quickFilter.value = 'all'
    tagFilter.value = []
    keyword.value = ''
    clearSelection()
  }

  return {
    viewMode,
    currentFolderId,
    quickFilter,
    tagFilter,
    keyword,
    sortField,
    sortOrder,
    sort,
    selectedIds,
    activeAssetId,
    selectionCount,
    hasSelection,
    hasActiveFilters,
    setViewMode,
    setFolder,
    setQuickFilter,
    setTagFilter,
    toggleTag,
    setKeyword,
    resetAllFilters,
    setSort,
    setActiveAsset,
    toggleSelect,
    clearSelection,
    selectAll,
    onLibraryChanged,
  }
})
