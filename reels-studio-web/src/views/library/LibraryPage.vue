<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useQuery, keepPreviousData } from '@tanstack/vue-query'
import { storeToRefs } from 'pinia'
import { LayoutGrid, Rows3, List, Plus, UploadCloud, Activity, ChevronDown, RefreshCw, Pencil, Trash2, Search } from 'lucide-vue-next'

import { useLibraryStore } from '@/stores/library'
import { useAssetStore } from '@/stores/asset'
import { useTaskCenterStore } from '@/stores/taskCenter'
import { useDownloadManagerStore } from '@/stores/downloadManager'
import { listAssets, getFilterCounts, getAssetDetail, updateAsset, deleteAsset, batchDeleteAssets, restoreAsset, batchRestoreAssets, duplicateAsset, updateReviewStatus, batchPermanentDeleteAssets, emptyTrash, type ReviewStatusManual } from '@/api/asset'

function statusLabel(s: ReviewStatusManual): string {
  return s === 'untagged' ? '未标签'
    : s === 'not_analyzed' ? '待拉片'
    : s === 'analyzed' ? '已拉片'
    : '爆点'
}
import { getFolderTree, createFolder, updateFolder, deleteFolder, moveAssetsToFolder } from '@/api/folder'
import { triggerAiParseBatch } from '@/api/asset-ai-parse'
import type { AssetViewMode, AssetSortField, AssetListItemDTO, AssetQuickFilter } from '@/types/asset'
import type { CreateLibraryPayload, FolderTreeNodeDTO } from '@/types/library'

import LibrarySwitcher from '@/components/library/LibrarySwitcher.vue'
import NewLibraryDialog from '@/components/library/NewLibraryDialog.vue'
import FolderTree from '@/components/library/FolderTree.vue'
import QuickFilters from '@/components/library/QuickFilters.vue'
import TagFilterPanel from '@/components/library/TagFilterPanel.vue'
import ActiveFilterBar from '@/components/library/ActiveFilterBar.vue'
import AssetGrid from '@/components/library/AssetGrid.vue'
import AssetWaterfall from '@/components/library/AssetWaterfall.vue'
import AssetList from '@/components/library/AssetList.vue'
import AssetSkeleton from '@/components/library/AssetSkeleton.vue'
import AssetEmpty from '@/components/library/AssetEmpty.vue'
import BatchActionBar from '@/components/library/BatchActionBar.vue'
import BatchTagDialog from '@/components/library/BatchTagDialog.vue'
import ReferToScriptDialog from '@/components/library/ReferToScriptDialog.vue'
import UploadDropzone from '@/components/library/UploadDropzone.vue'
import BatchUploadDialog from '@/components/library/BatchUploadDialog.vue'
import UrlImportDialog from '@/components/library/UrlImportDialog.vue'
import { useRouter, useRoute } from 'vue-router'
import AssetDetailPanel from '@/views/asset/AssetDetailPanel.vue'
import AiGenerateScriptDialog from '@/views/script/AiGenerateScriptDialog.vue'
import AssetInfoSidebar from '@/components/library/AssetInfoSidebar.vue'
import AssetContextMenu from '@/components/library/AssetContextMenu.vue'
import { AppSelect, AppDropdownMenu, AppDropdownMenuItem } from '@/components/primitives'
import AppDialog from '@/components/primitives/AppDialog.vue'
import { useRole } from '@/composables/useRole'
const { canManageLibrary, canManageFolder } = useRole()

const libraryStore = useLibraryStore()
const assetStore = useAssetStore()
const downloadManager = useDownloadManagerStore()
const { libraries, currentLibraryId, currentLibrary } = storeToRefs(libraryStore)
const { viewMode, currentFolderId, quickFilter, tagFilter, keyword, sort, selectedIds, activeAssetId } = storeToRefs(assetStore)

const dialogOpen = ref(false)
const dialogError = ref<string | null>(null)
const batchUploadOpen = ref(false)
const urlImportOpen = ref(false)
const page = ref(1)
const pageSize = ref(30)
const detailAsset = ref<AssetListItemDTO | null>(null)
const globalDragActive = ref(false)
let dragLeaveTimer: ReturnType<typeof setTimeout> | null = null

function isExternalFileDrag(e: DragEvent): boolean {
  // 外部文件拖拽 dataTransfer.types 会包含 'Files';内部素材拖拽用自定义 mime
  return Array.from(e.dataTransfer?.types ?? []).includes('Files')
}

function onGlobalDragOver(e: DragEvent) {
  if (!currentLibraryId.value) return
  if (quickFilter.value === 'trash') return  // 回收站不允许上传
  // 只响应外部文件拖拽,内部素材卡拖拽不触发上传遮罩
  if (!isExternalFileDrag(e)) return
  e.preventDefault()
  if (dragLeaveTimer) { clearTimeout(dragLeaveTimer); dragLeaveTimer = null }
  globalDragActive.value = true
}

function onGlobalDragLeave() {
  // 延迟消除，防止子元素边界抖动
  dragLeaveTimer = setTimeout(() => { globalDragActive.value = false }, 100)
}

function onGlobalDrop(e: DragEvent) {
  if (!currentLibraryId.value) return
  if (quickFilter.value === 'trash') return  // 回收站不允许上传
  if (!isExternalFileDrag(e)) return
  e.preventDefault()
  globalDragActive.value = false
  if (e.dataTransfer?.files?.length) {
    batchUploadOpen.value = true
    // 把文件传给 BatchUploadDialog（通过 ref）
    pendingFiles.value = e.dataTransfer.files
  }
}

const pendingFiles = ref<FileList | null>(null)

// ── 单击选中 → 右侧信息栏 ──
const activeAsset = computed<AssetListItemDTO | null>(() =>
  activeAssetId.value != null
    ? assets.value.find(a => a.id === activeAssetId.value) ?? null
    : null
)

function onSelectAsset(id: number) {
  if (activeAssetId.value === id) {
    assetStore.setActiveAsset(null)
    if (selectedIds.value.has(id)) assetStore.toggleSelect(id)
  } else {
    assetStore.setActiveAsset(id)
  }
}

// ── 右键菜单 ──
const ctxMenu = ref<{ x: number; y: number; asset: AssetListItemDTO } | null>(null)

// AI 生成脚本弹窗：从素材库入口触发
const aiScriptGenOpen = ref(false)
const aiScriptGenAsset = ref<AssetListItemDTO | null>(null)

function onCardContextMenu(id: number, event: MouseEvent) {
  const asset = assets.value.find(a => a.id === id)
  if (!asset) return
  assetStore.setActiveAsset(id)
  ctxMenu.value = { x: event.clientX, y: event.clientY, asset }
}

const router = useRouter()
const route = useRoute()

// ── URL 同步：刷新可恢复筛选组合 ──
const detailTriggerOnMount = ref<'P1' | 'P2' | null>(null)

onMounted(async () => {
  const q = route.query
  if (typeof q.folder === 'string' && q.folder) {
    const id = Number(q.folder)
    if (!Number.isNaN(id)) assetStore.setFolder(id)
  }
  if (typeof q.filter === 'string' && q.filter) {
    assetStore.setQuickFilter(q.filter as AssetQuickFilter)
  }
  if (typeof q.tags === 'string' && q.tags) {
    assetStore.setTagFilter(q.tags.split(',').filter(Boolean))
  }
  if (typeof q.q === 'string' && q.q) {
    assetStore.setKeyword(q.q)
  }

  // AI 生成脚本 Dialog 的引导跳转入口: ?detailAssetId=123&trigger=P1|P2
  // 加载素材详情后内联打开 AssetDetailPanel,并把 trigger 透传下去让它自动弹确认框
  if (typeof q.detailAssetId === 'string' && q.detailAssetId) {
    const aid = Number(q.detailAssetId)
    if (Number.isFinite(aid) && aid > 0) {
      try {
        const res = await getAssetDetail(aid)
        detailAsset.value = res.data.data as unknown as AssetListItemDTO
        if (q.trigger === 'P1' || q.trigger === 'P2') {
          detailTriggerOnMount.value = q.trigger
        }
      } catch {
        showToast('素材不存在或已被删除')
      } finally {
        // 清掉 query 避免刷新再次触发
        router.replace({ query: { ...route.query, detailAssetId: undefined, trigger: undefined } }).catch(() => {})
      }
    }
  }
})

let urlSyncTimer: number | undefined
watch(
  [currentFolderId, quickFilter, tagFilter, keyword],
  () => {
    page.value = 1
    if (urlSyncTimer) window.clearTimeout(urlSyncTimer)
    urlSyncTimer = window.setTimeout(() => {
      const query: Record<string, string> = {}
      if (currentFolderId.value != null) query.folder = String(currentFolderId.value)
      if (quickFilter.value !== 'all') query.filter = quickFilter.value
      if (tagFilter.value.length > 0) query.tags = tagFilter.value.join(',')
      if (keyword.value.trim()) query.q = keyword.value.trim()
      router.replace({ query }).catch(() => {})
    }, 200)
  },
  { deep: true },
)

function openAiGenScriptDialog(asset: AssetListItemDTO) {
  aiScriptGenAsset.value = asset
  aiScriptGenOpen.value = true
}

async function onCtxAction(action: string, asset: AssetListItemDTO) {
  switch (action) {
    case 'ai-gen-script':
      openAiGenScriptDialog(asset)
      break

    case 'ai-understand':
      triggerAiParseBatch([asset.id], 'P2').then(() => {
        taskCenter.open('ai')
        assetListQuery.refetch()
      })
      break

    case 'breakdown':
      router.push({ name: 'breakdown', params: { assetId: String(asset.id) } })
      break

    case 'add-to-folder': {
      // 单条素材走批量移动弹窗:先清空选择再勾选当前素材
      assetStore.clearSelection()
      assetStore.toggleSelect(asset.id)
      openMoveDialog()
      break
    }

    case 'export': {
      const url = (asset as AssetListItemDTO & { playbackUrl?: string | null }).playbackUrl ?? asset.sourceUrl
      if (!url) {
        try {
          const res = await getAssetDetail(asset.id)
          const fullUrl = res.data.data.playbackUrl ?? asset.sourceUrl
          if (!fullUrl) { showToast('该素材暂无可下载的文件源'); return }
          downloadManager.startDownload(fullUrl, asset.title, asset.id)
        } catch (e) {
          showToast(e instanceof Error ? e.message : '读取素材源失败')
        }
      } else {
        downloadManager.startDownload(url, asset.title, asset.id)
      }
      break
    }

    case 'rename':
      openRenameDialog(asset)
      break

    case 'duplicate':
      try {
        const res = await duplicateAsset(asset.id)
        showToast(`已创建副本:${res.data.data.title}`)
        assetListQuery.refetch()
        filterCountsQuery.refetch()
      } catch (e) {
        showToast(e instanceof Error ? e.message : '创建副本失败')
      }
      break

    case 'status:untagged':
    case 'status:not_analyzed':
    case 'status:analyzed':
    case 'status:highlight': {
      // V29 · 四状态互斥:单素材切换 review_status
      const next = action.slice('status:'.length) as ReviewStatusManual
      if (asset.reviewStatus === next) break
      try {
        await updateReviewStatus(asset.id, next)
        assetListQuery.refetch()
        filterCountsQuery.refetch()
        showToast(statusLabel(next) + ' · 已更新')
      } catch (e) {
        showToast(e instanceof Error ? e.message : '状态切换失败')
      }
      break
    }

    case 'trash':
      openDeleteConfirm([asset])
      break

    case 'restore':
      restoreOne(asset.id)
      break
  }
}


// ── 素材软删 / 恢复 ──────────────────────────────────────────────────────────
const deleteConfirm = ref<{ assets: AssetListItemDTO[] } | null>(null)
const deleteSubmitting = ref(false)
const deleteError = ref<string | null>(null)

function openDeleteConfirm(items: AssetListItemDTO[]) {
  if (items.length === 0) return
  deleteConfirm.value = { assets: items }
  deleteError.value = null
}
function closeDeleteConfirm() {
  if (deleteSubmitting.value) return
  deleteConfirm.value = null
  deleteError.value = null
}

async function confirmDelete() {
  if (!deleteConfirm.value) return
  const items = deleteConfirm.value.assets
  deleteSubmitting.value = true
  deleteError.value = null
  try {
    if (items.length === 1) {
      await deleteAsset(items[0].id)
      showToast('已移至回收站')
    } else {
      const res = await batchDeleteAssets(items.map(a => a.id))
      const { affected, skipped } = res.data.data
      showToast(skipped > 0
        ? `${affected} 项已移至回收站,${skipped} 项跳过`
        : `已将 ${affected} 项移至回收站`)
    }
    if (detailAsset.value && items.some(a => a.id === detailAsset.value!.id)) {
      detailAsset.value = null
    }
    assetStore.clearSelection()
    deleteConfirm.value = null
    assetListQuery.refetch()
    filterCountsQuery.refetch()
    folderTreeQuery.refetch()
  } catch (e) {
    deleteError.value = e instanceof Error ? e.message : '删除失败'
  } finally {
    deleteSubmitting.value = false
  }
}

async function restoreOne(id: number) {
  try {
    await restoreAsset(id)
    showToast('已恢复')
    assetListQuery.refetch()
    filterCountsQuery.refetch()
    folderTreeQuery.refetch()
  } catch (e) {
    showToast(e instanceof Error ? e.message : '恢复失败')
  }
}

async function onBatchRestore() {
  const ids = Array.from(selectedIds.value)
  if (ids.length === 0) return
  try {
    const res = await batchRestoreAssets(ids)
    const { affected, skipped } = res.data.data
    showToast(skipped > 0 ? `${affected} 项已恢复,${skipped} 项跳过` : `已恢复 ${affected} 项`)
    assetStore.clearSelection()
    assetListQuery.refetch()
    filterCountsQuery.refetch()
    folderTreeQuery.refetch()
  } catch (e) {
    showToast(e instanceof Error ? e.message : '恢复失败')
  }
}

function onBatchDelete() {
  const items = assets.value.filter(a => selectedIds.value.has(a.id))
  openDeleteConfirm(items)
}

// ── 永久删除(彻底清除)──────────────────────────────────────────────────────
// 两种触发:
//   1) 回收站模式下勾选 N 项 → 批量彻底删除(mode='selected')
//   2) 点击"清空回收站"按钮 → 清空当前素材库全部回收站(mode='all')
const purgeConfirm = ref<{ mode: 'selected' | 'all'; ids: number[]; count: number } | null>(null)
const purgeSubmitting = ref(false)
const purgeError = ref<string | null>(null)

function openPurgeSelectedConfirm() {
  const ids = Array.from(selectedIds.value)
  if (ids.length === 0) return
  purgeConfirm.value = { mode: 'selected', ids, count: ids.length }
  purgeError.value = null
}

function openPurgeAllConfirm() {
  const total = filterCounts.value.trash ?? 0
  if (total === 0) {
    showToast('回收站已是空的')
    return
  }
  purgeConfirm.value = { mode: 'all', ids: [], count: total }
  purgeError.value = null
}

function closePurgeConfirm() {
  if (purgeSubmitting.value) return
  purgeConfirm.value = null
  purgeError.value = null
}

async function confirmPurge() {
  if (!purgeConfirm.value) return
  purgeSubmitting.value = true
  purgeError.value = null
  try {
    let affected = 0
    let skipped = 0
    if (purgeConfirm.value.mode === 'selected') {
      const res = await batchPermanentDeleteAssets(purgeConfirm.value.ids)
      affected = res.data.data.affected
      skipped = res.data.data.skipped
    } else {
      const res = await emptyTrash(currentLibraryId.value ?? undefined)
      affected = res.data.data.affected
      skipped = res.data.data.skipped
    }
    const parts = [`已彻底删除 ${affected} 项`]
    if (skipped > 0) parts.push(`${skipped} 项跳过(被成品引用或已被清理)`)
    showToast(parts.join(','))
    assetStore.clearSelection()
    purgeConfirm.value = null
    assetListQuery.refetch()
    filterCountsQuery.refetch()
    folderTreeQuery.refetch()
  } catch (e) {
    purgeError.value = e instanceof Error ? e.message : '彻底删除失败'
  } finally {
    purgeSubmitting.value = false
  }
}

function onDetailDelete(asset: AssetListItemDTO) {
  openDeleteConfirm([asset])
}

// ── 批量打标签 ──────────────────────────────────────────────────────────────
const batchTagOpen = ref(false)
function onBatchTag() {
  if (selectedIds.value.size === 0) return
  batchTagOpen.value = true
}
function onBatchTagDone(affected: number) {
  showToast(`已为 ${affected} 条素材更新标签`)
  assetStore.clearSelection()
  assetListQuery.refetch()
}

// ── 批量下载 ────────────────────────────────────────────────────────────────
const batchDownloading = ref(false)
async function onBatchDownload() {
  const ids = Array.from(selectedIds.value)
  if (ids.length === 0) return
  batchDownloading.value = true
  try {
    const items: { url: string; filename: string; assetId: number }[] = []
    for (const id of ids) {
      const asset = assets.value.find(a => a.id === id)
      const url = (asset as any)?.playbackUrl ?? asset?.sourceUrl
      if (url) {
        items.push({ url, filename: asset?.title ?? `asset-${id}`, assetId: id })
      } else {
        // 列表项无 playbackUrl，拉一次详情
        try {
          const res = await getAssetDetail(id)
          const fullUrl = res.data.data.playbackUrl ?? asset?.sourceUrl
          if (fullUrl) items.push({ url: fullUrl, filename: asset?.title ?? `asset-${id}`, assetId: id })
        } catch { /* 跳过拉取失败的素材 */ }
      }
    }
    if (items.length === 0) { showToast('所选素材均无可下载文件'); return }
    downloadManager.startBatchDownload(items)
    showToast(`已加入下载队列：${items.length} 条`)
  } finally {
    batchDownloading.value = false
  }
}

// ── 批量引用到脚本 ─────────────────────────────────────────────────────────
const referScriptOpen = ref(false)
function onBatchReferScript() {
  if (selectedIds.value.size === 0) return
  referScriptOpen.value = true
}
function onReferScriptPick(scriptId: number) {
  const ids = Array.from(selectedIds.value)
  if (ids.length === 0) return
  assetStore.clearSelection()
  router.push({
    name: 'script-editor',
    params: { id: scriptId },
    query: { refAssets: ids.join(',') },
  })
}

// ── 素材重命名 ──────────────────────────────────────────────────────────────
const renameDialog = ref<{ asset: AssetListItemDTO; name: string } | null>(null)
const renameSubmitting = ref(false)
const renameError = ref<string | null>(null)

function openRenameDialog(asset: AssetListItemDTO) {
  renameDialog.value = { asset, name: asset.title }
  renameError.value = null
}
function closeRenameDialog() {
  if (renameSubmitting.value) return
  renameDialog.value = null
  renameError.value = null
}
async function submitRename() {
  if (!renameDialog.value) return
  const name = renameDialog.value.name.trim()
  if (!name) {
    renameError.value = '请输入素材名称'
    return
  }
  if (name.length > 200) {
    renameError.value = '标题长度上限 200'
    return
  }
  if (name === renameDialog.value.asset.title) {
    closeRenameDialog()
    return
  }
  renameSubmitting.value = true
  renameError.value = null
  try {
    await updateAsset(renameDialog.value.asset.id, { title: name })
    showToast('已更新')
    renameDialog.value = null
    assetListQuery.refetch()
  } catch (e) {
    renameError.value = e instanceof Error ? e.message : '更新失败'
  } finally {
    renameSubmitting.value = false
  }
}

// ── 批量移动到文件夹弹窗 ────────────────────────────────────────────────────
const moveDialog = ref<{ targetFolderId: number | null } | null>(null)
const moveSubmitting = ref(false)
const moveError = ref<string | null>(null)

function openMoveDialog() {
  if (selectedIds.value.size === 0) return
  moveDialog.value = { targetFolderId: null }
  moveError.value = null
}
function closeMoveDialog() {
  if (moveSubmitting.value) return
  moveDialog.value = null
  moveError.value = null
}
async function submitMove() {
  if (!moveDialog.value || !currentLibraryId.value) return
  moveSubmitting.value = true
  moveError.value = null
  try {
    await moveAssetsToFolder({
      assetIds: Array.from(selectedIds.value),
      targetFolderId: moveDialog.value.targetFolderId,
      libraryId: currentLibraryId.value,
    })
    showToast('已移动')
    assetStore.clearSelection()
    moveDialog.value = null
    assetListQuery.refetch()
    folderTreeQuery.refetch()
  } catch (e) {
    moveError.value = e instanceof Error ? e.message : '移动失败'
  } finally {
    moveSubmitting.value = false
  }
}

// ── 简易 toast ──────────────────────────────────────────────────────────────
const toastMsg = ref<string | null>(null)
let toastTimer: number | undefined
function showToast(msg: string) {
  toastMsg.value = msg
  if (toastTimer) window.clearTimeout(toastTimer)
  toastTimer = window.setTimeout(() => { toastMsg.value = null }, 2200)
}

const contextMenuMode = computed<'normal' | 'trash'>(() =>
  quickFilter.value === 'trash' ? 'trash' : 'normal'
)

// ── 当前文件夹名 ──
const currentFolderName = computed<string | null>(() => {
  if (currentFolderId.value == null) return null
  const folders = folderTreeQuery.data.value ?? []
  return folders.find(f => f.id === currentFolderId.value)?.name ?? null
})

function openDetail(id: number) {
  const target = assets.value.find((a) => a.id === id) ?? null
  detailAsset.value = target
  // 双击进入详情时同步右侧信息栏,避免 sidebar 仍显示上一次选中的素材
  if (target) {
    assetStore.setActiveAsset(id)
  }
}

onMounted(async () => {
  try {
    await libraryStore.fetchAll()
  } catch {
    /* error 已写入 store.error */
  }
})

// F2:切换素材库 → 清局部状态、刷新文件夹和列表
watch(currentLibraryId, () => {
  assetStore.onLibraryChanged()
  page.value = 1
})

const folderTreeQuery = useQuery({
  queryKey: ['folder-tree', currentLibraryId],
  enabled: computed(() => currentLibraryId.value != null),
  queryFn: async () => {
    const res = await getFolderTree(currentLibraryId.value!)
    return res.data.data
  },
})

// AppSelect 格式的文件夹选项
const folderOptions = computed(() => {
  const folders = folderTreeQuery.data.value ?? []
  return [
    { label: '根目录(不属于任何文件夹)', value: null as number | null },
    ...folders.map((f: { id: number; path: string }) => ({
      label: f.path,
      value: f.id,
    })),
  ]
})

const ACTIVE_STATUSES = ['pending', 'analyzing', 'running']

const assetListQuery = useQuery({
  queryKey: ['assets', currentLibraryId, currentFolderId, quickFilter, tagFilter, keyword, sort, page, pageSize] as const,
  enabled: computed(() => currentLibraryId.value != null),
  queryFn: async () => {
    const res = await listAssets({
      libraryId: currentLibraryId.value!,
      folderId: currentFolderId.value ?? undefined,
      page: page.value,
      size: pageSize.value,
      sort: sort.value,
      quickFilter: quickFilter.value,
      tags: tagFilter.value.length > 0 ? tagFilter.value : undefined,
      keyword: keyword.value || undefined,
    })
    return res.data.data
  },
  // 列表中有素材正在排队/解析时,2s 自动刷新卡片角标,状态同步更及时
  refetchInterval: (query) => {
    const items = (query.state.data as { items?: { analysisStatus: string }[] } | undefined)?.items ?? []
    return items.some(a => ACTIVE_STATUSES.includes(a.analysisStatus)) ? 2000 : false
  },
  refetchIntervalInBackground: false,
  placeholderData: keepPreviousData,
})

// ── 快捷筛选计数 ──────────────────────────────────────────────────────────
const filterCountsQuery = useQuery({
  queryKey: ['filter-counts', currentLibraryId] as const,
  enabled: computed(() => currentLibraryId.value != null),
  queryFn: async () => {
    const res = await getFilterCounts(currentLibraryId.value!)
    return res.data.data
  },
})

const filterCounts = computed<Partial<Record<AssetQuickFilter, number>>>(() => {
  const d = filterCountsQuery.data.value
  if (!d) return {}
  return {
    all: d.all,
    untagged: d.untagged,
    pending_review: d.pendingReview,
    reviewed: d.reviewed,
    highlight: d.highlight,
    recent: d.recent,
    trash: d.trash,
  }
})

/** 快捷筛选的标题映射 */
const quickFilterLabels: Record<AssetQuickFilter, string> = {
  all: '全部',
  untagged: '未标签',
  pending_review: '待拉片',
  reviewed: '已拉片',
  highlight: '爆点片段',
  recent: '最近使用',
  trash: '回收站',
}

// ── AI 解析 Dialog · V28 走全局 taskCenter store,LibraryPage 不再本地承载弹窗 ──
const taskCenter = useTaskCenterStore()

const batchAiParsing = ref(false)

// M2 · 引擎选择(批量弹窗 + 记忆)

// ── 批量 AI 解析确认弹窗 ──
// 已解析(done)需要剔除并提示;running/analyzing 视为进行中,也不重复入队
const batchAiConfirmOpen = ref(false)
const batchAiSelected = computed<AssetListItemDTO[]>(() =>
  assets.value.filter(a => selectedIds.value.has(a.id))
)
const batchAiAlreadyDone = computed(() =>
  batchAiSelected.value.filter(a => a.analysisStatus === 'done')
)
const batchAiInProgress = computed(() =>
  batchAiSelected.value.filter(a => ACTIVE_STATUSES.includes(a.analysisStatus))
)
const batchAiPending = computed(() =>
  batchAiSelected.value.filter(a =>
    a.analysisStatus !== 'done' && !ACTIVE_STATUSES.includes(a.analysisStatus)
  )
)

function onBatchAiParse() {
  if (selectedIds.value.size === 0) return
  batchAiConfirmOpen.value = true
}

async function confirmBatchAiParse() {
  const ids = batchAiPending.value.map(a => a.id)
  if (ids.length === 0) {
    batchAiConfirmOpen.value = false
    return
  }
  batchAiParsing.value = true
  try {
    await triggerAiParseBatch(ids, 'P2')
    assetStore.clearSelection()
    batchAiConfirmOpen.value = false
    // 打开 AI 内容解析弹窗让用户看到进度
    taskCenter.open('ai')
    assetListQuery.refetch()
  } catch {
    // 静默
  } finally {
    batchAiParsing.value = false
  }
}

function onUploadDone() {
  assetListQuery.refetch()
  filterCountsQuery.refetch()
}

/** 点击文件夹 → 重置快捷筛选为「全部」,两者互斥 */
function onFolderSelect(id: number | null) {
  assetStore.setFolder(id)
  page.value = 1
}

/** 快捷筛选切换 → 清空文件夹选择,两者互斥 */
function onQuickFilterChange(f: AssetQuickFilter) {
  assetStore.setQuickFilter(f)
  page.value = 1
}

// ── 素材卡拖拽:写入 dataTransfer,供 FolderTree 节点接收 ──────────────────────
function onAssetDragStart(id: number, event: DragEvent) {
  // 若拖动的卡片在当前多选中,一并带走所有选中 id;否则只带当前一个
  const ids = selectedIds.value.has(id) && selectedIds.value.size > 1
    ? Array.from(selectedIds.value)
    : [id]
  event.dataTransfer?.setData('application/x-reels-asset-ids', JSON.stringify(ids))
  if (event.dataTransfer) event.dataTransfer.effectAllowed = 'move'
}

const movingAssets = ref(false)

async function onDropAssetsToFolder(targetFolderId: number | null, event: DragEvent) {
  if (!currentLibraryId.value) return
  const raw = event.dataTransfer?.getData('application/x-reels-asset-ids')
  if (!raw) return
  let ids: number[] = []
  try {
    ids = JSON.parse(raw)
  } catch {
    return
  }
  if (!Array.isArray(ids) || ids.length === 0) return

  // 短路:已在目标文件夹的不调接口
  const toMove = assets.value
    .filter(a => ids.includes(a.id))
    // 列表项没带 folderId,这里按 currentFolderId 判断:
    // 如果 currentFolderId 与 target 相同则不用动
    .map(a => a.id)
  if (currentFolderId.value === targetFolderId) return
  if (toMove.length === 0) return

  movingAssets.value = true
  try {
    await moveAssetsToFolder({
      assetIds: toMove,
      targetFolderId,
      libraryId: currentLibraryId.value,
    })
    assetStore.clearSelection()
    assetListQuery.refetch()
    folderTreeQuery.refetch()
  } catch (e) {
    dialogError.value = e instanceof Error ? e.message : '移动失败'
    setTimeout(() => (dialogError.value = null), 3000)
  } finally {
    movingAssets.value = false
  }
}

// ── 拖拽文件夹改父级 ────────────────────────────────────────────────────────
async function onDropFolderToFolder(
  sourceFolderId: number,
  targetFolderId: number | null,
  _event: DragEvent,
) {
  if (sourceFolderId === targetFolderId) return
  const allNodes = folderTreeQuery.data.value ?? []
  const source = allNodes.find(n => n.id === sourceFolderId)
  if (!source) return
  // 前端再校验一次:不能拖到自己的后代
  if (targetFolderId != null) {
    const target = allNodes.find(n => n.id === targetFolderId)
    if (!target) return
    if (target.path === source.path || target.path.startsWith(source.path + '/')) return
    if (source.parentId === targetFolderId) return
  } else {
    if (source.parentId == null) return
  }
  try {
    // 后端约定:parentId == 0 表示移到根,非 0 为父节点 id
    await updateFolder(sourceFolderId, { parentId: targetFolderId ?? 0 })
    folderTreeQuery.refetch()
  } catch (e) {
    dialogError.value = e instanceof Error ? e.message : '移动文件夹失败'
    setTimeout(() => (dialogError.value = null), 3000)
  }
}

// ── 文件夹 CRUD:菜单 + 新建/重命名/删除弹窗 ──────────────────────────────────
const folderMenu = ref<{ x: number; y: number; node: FolderTreeNodeDTO } | null>(null)
const folderMenuRef = ref<HTMLDivElement | null>(null)

function onFolderMenuRequest(node: FolderTreeNodeDTO, event: MouseEvent) {
  folderMenu.value = { x: event.clientX, y: event.clientY, node }
}
function closeFolderMenu() {
  folderMenu.value = null
}
function onFolderMenuClickOutside(e: MouseEvent) {
  if (folderMenu.value && folderMenuRef.value && !folderMenuRef.value.contains(e.target as Node)) {
    closeFolderMenu()
  }
}
watch(folderMenu, (v) => {
  if (v) document.addEventListener('mousedown', onFolderMenuClickOutside, true)
  else document.removeEventListener('mousedown', onFolderMenuClickOutside, true)
})

// 文件夹编辑弹窗(新建根 / 新建子 / 重命名 共用)
type FolderEditMode = 'create-root' | 'create-child' | 'rename'
const folderEdit = ref<{ mode: FolderEditMode; parentId: number | null; targetId: number | null; name: string } | null>(null)
const folderEditSubmitting = ref(false)
const folderEditError = ref<string | null>(null)

const folderEditTitle = computed(() => {
  if (!folderEdit.value) return ''
  return folderEdit.value.mode === 'rename' ? '重命名文件夹' : '新建文件夹'
})

function openCreateRoot() {
  folderEdit.value = { mode: 'create-root', parentId: null, targetId: null, name: '' }
}
function openCreateChild(node: FolderTreeNodeDTO) {
  folderEdit.value = { mode: 'create-child', parentId: node.id, targetId: null, name: '' }
  closeFolderMenu()
}
function openRename(node: FolderTreeNodeDTO) {
  folderEdit.value = { mode: 'rename', parentId: null, targetId: node.id, name: node.name }
  closeFolderMenu()
}
function closeFolderEdit() {
  folderEdit.value = null
  folderEditError.value = null
}

async function submitFolderEdit() {
  if (!folderEdit.value || !currentLibraryId.value) return
  const name = folderEdit.value.name.trim()
  if (!name) {
    folderEditError.value = '请输入文件夹名称'
    return
  }
  folderEditSubmitting.value = true
  folderEditError.value = null
  try {
    if (folderEdit.value.mode === 'rename' && folderEdit.value.targetId != null) {
      await updateFolder(folderEdit.value.targetId, { name })
    } else {
      await createFolder({
        libraryId: currentLibraryId.value,
        parentId: folderEdit.value.parentId,
        name,
      })
    }
    closeFolderEdit()
    folderTreeQuery.refetch()
  } catch (e) {
    folderEditError.value = e instanceof Error ? e.message : '操作失败'
  } finally {
    folderEditSubmitting.value = false
  }
}

// 删除文件夹:前端预判是否为空,空才走后端 DELETE
const folderDelete = ref<{ node: FolderTreeNodeDTO; blocked: boolean } | null>(null)
const folderDeleteSubmitting = ref(false)
const folderDeleteError = ref<string | null>(null)

function openDelete(node: FolderTreeNodeDTO) {
  closeFolderMenu()
  // 是否有子文件夹:扫描 folderTreeQuery 返回的扁平列表
  const allNodes = folderTreeQuery.data.value ?? []
  const hasChildren = allNodes.some(n => n.parentId === node.id)
  const blocked = node.assetCount > 0 || hasChildren
  folderDelete.value = { node, blocked }
  folderDeleteError.value = null
}
function closeFolderDelete() {
  folderDelete.value = null
  folderDeleteError.value = null
}
async function confirmFolderDelete() {
  if (!folderDelete.value || folderDelete.value.blocked) return
  folderDeleteSubmitting.value = true
  folderDeleteError.value = null
  try {
    await deleteFolder(folderDelete.value.node.id)
    // 若当前选中的文件夹是被删的,回到全部素材
    if (currentFolderId.value === folderDelete.value.node.id) {
      assetStore.setFolder(null)
    }
    closeFolderDelete()
    folderTreeQuery.refetch()
    assetListQuery.refetch()
  } catch (e) {
    // 兜底:服务端返回 FOLDER_NOT_EMPTY(前端缓存陈旧场景)
    folderDeleteError.value = e instanceof Error ? e.message : '删除失败'
  } finally {
    folderDeleteSubmitting.value = false
  }
}

const assets = computed(() => assetListQuery.data.value?.items ?? [])
const total = computed(() => assetListQuery.data.value?.total ?? 0)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))

const viewModes: { key: AssetViewMode; label: string; icon: unknown }[] = [
  { key: 'grid',      label: '网格', icon: LayoutGrid },
  { key: 'waterfall', label: '瀑布', icon: Rows3 },
  { key: 'list',      label: '列表', icon: List },
]

const currentViewIcon = computed(() =>
  viewModes.find(m => m.key === viewMode.value)?.icon ?? LayoutGrid
)

const sortOptions: { value: `${AssetSortField}:asc` | `${AssetSortField}:desc`; label: string }[] = [
  { value: 'createdAt:desc', label: '最新' },
  { value: 'createdAt:asc',  label: '最早' },
  { value: 'rating:desc',    label: '评分' },
  { value: 'duration:desc',  label: '时长' },
  { value: 'fileSize:desc',  label: '大小' },
]

function onSortChange(value: string) {
  const [field, order] = value.split(':') as [AssetSortField, 'asc' | 'desc']
  assetStore.setSort(field, order)
  page.value = 1
}

async function onCreateLibrary(payload: CreateLibraryPayload) {
  dialogError.value = null
  try {
    await libraryStore.create(payload)
    dialogOpen.value = false
  } catch (e) {
    dialogError.value = e instanceof Error ? e.message : '创建失败'
  }
}
</script>

<template>
  <div
    class="lp"
    @dragover="onGlobalDragOver"
    @dragleave="onGlobalDragLeave"
    @drop="onGlobalDrop"
  >
    <!-- 全局拖拽提示 -->
    <Transition name="drop-hint">
      <div v-if="globalDragActive" class="lp-drop-hint">
        <UploadCloud :size="40" :stroke-width="1.5" />
        <div class="lp-drop-hint-text">松手上传视频</div>
      </div>
    </Transition>

    <!-- 左侧边栏:LibrarySwitcher 顶部置顶(F2 改造 8) -->
    <aside class="lp-side">
      <LibrarySwitcher @create="dialogOpen = true" @change="() => (page = 1)" />
      <Transition name="drop-hint">
        <UploadDropzone
          v-if="globalDragActive"
          :library-id="currentLibraryId"
          :folder-id="currentFolderId"
          @done="onUploadDone"
        />
      </Transition>
      <FolderTree
        :nodes="folderTreeQuery.data.value ?? []"
        :selected-id="currentFolderId"
        :loading="folderTreeQuery.isFetching.value"
        @select="onFolderSelect"
        @create-root="openCreateRoot"
        @menu-request="onFolderMenuRequest"
        @drop-assets="onDropAssetsToFolder"
        @drop-folder="onDropFolderToFolder"
      />
      <QuickFilters
        :value="quickFilter"
        :counts="filterCounts"
        @change="onQuickFilterChange"
      />
      <TagFilterPanel
        :selected="tagFilter"
        :disabled="quickFilter === 'untagged'"
        @toggle="(t: string) => assetStore.toggleTag(t)"
        @clear="assetStore.setTagFilter([])"
      />

      <!-- 回收站:视图模式切换,不和快捷筛选并列 -->
      <div class="lp-side-bottom">
        <button
          type="button"
          class="lp-trash-entry"
          :class="{ 'lp-trash-active': quickFilter === 'trash' }"
          @click="onQuickFilterChange(quickFilter === 'trash' ? 'all' : 'trash')"
        >
          <Trash2 :size="14" :stroke-width="1.5" />
          <span class="lp-trash-label">
            {{ quickFilter === 'trash' ? '退出回收站' : '回收站' }}
          </span>
          <span v-if="filterCounts.trash != null" class="lp-trash-count">
            {{ filterCounts.trash }}
          </span>
        </button>
      </div>
    </aside>

    <!-- 主区 · detailAsset 非空时内联替换为详情视图 -->
    <section class="lp-main">
      <AssetDetailPanel
        v-if="detailAsset"
        :asset="detailAsset"
        :trigger-on-mount="detailTriggerOnMount"
        @back="detailAsset = null; detailTriggerOnMount = null"
        @delete="onDetailDelete"
        @rename="openRenameDialog"
      />
      <template v-else>
      <header class="lp-head">
        <div class="lp-head-left">
          <span class="lp-title">
            {{ currentLibrary?.name ?? '请选择素材库' }}
          </span>
          <span class="lp-count">· {{ total }} 条</span>
          <div class="lp-keyword-wrap">
            <Search :size="13" :stroke-width="1.5" class="lp-keyword-icon" />
            <input
              :value="keyword"
              type="text"
              class="lp-keyword-input"
              placeholder="搜索标题 / 描述"
              @input="(e) => assetStore.setKeyword((e.target as HTMLInputElement).value)"
            />
          </div>
        </div>

        <div class="lp-head-right">
          <!-- 回收站模式:清空按钮(仅在有内容时可用) -->
          <button
            v-if="quickFilter === 'trash'"
            type="button"
            class="lp-empty-trash-btn"
            :disabled="(filterCounts.trash ?? 0) === 0"
            title="彻底清空回收站(不可恢复)"
            @click="openPurgeAllConfirm"
          >
            <Trash2 :size="13" :stroke-width="1.5" />
            <span>清空回收站</span>
          </button>
          <button type="button" class="lp-icon-btn" title="刷新列表" @click="assetListQuery.refetch()">
            <RefreshCw :size="15" :stroke-width="1.5" />
          </button>
          <button type="button" class="lp-icon-btn" title="AI 解析队列" @click="taskCenter.open('ai')">
            <Activity :size="15" :stroke-width="1.5" />
          </button>
          <button type="button" class="lp-icon-btn" title="批量上传" :disabled="!currentLibraryId || quickFilter === 'trash'" @click="batchUploadOpen = true">
            <UploadCloud :size="15" :stroke-width="1.5" />
          </button>
          <!-- URL 导入入口已隐藏:优先走浏览器插件采集 -->
          <!--
          <button type="button" class="lp-icon-btn" title="URL 导入" :disabled="!currentLibraryId" @click="urlImportOpen = true">
            <IconLink :size="15" :stroke-width="1.5" />
          </button>
          -->


          <div class="lp-sort">
            <AppSelect
              :model-value="sort"
              size="sm"
              :options="sortOptions"
              @update:model-value="(v: string) => onSortChange(v)"
            />
          </div>

          <AppDropdownMenu align="end">
            <template #trigger>
              <button type="button" class="lp-icon-btn lp-view-trigger" title="视图切换">
                <component :is="currentViewIcon" :size="15" :stroke-width="1.5" />
                <ChevronDown :size="10" :stroke-width="2" class="lp-view-chevron" />
              </button>
            </template>
            <AppDropdownMenuItem
              v-for="m in viewModes"
              :key="m.key"
              @select="() => assetStore.setViewMode(m.key)"
            >
              <template #leading>
                <component :is="m.icon" :size="14" :stroke-width="1.5" />
              </template>
              {{ m.label }}
            </AppDropdownMenuItem>
          </AppDropdownMenu>
        </div>
      </header>

      <ActiveFilterBar
        v-if="libraries.length > 0"
        :folder-name="currentFolderName"
        :folder-path="currentFolderName"
        :quick-filter="quickFilter"
        :quick-filter-label="quickFilterLabels[quickFilter]"
        :tags="tagFilter"
        :keyword="keyword"
        @clear-folder="assetStore.setFolder(null)"
        @clear-quick-filter="assetStore.setQuickFilter('all')"
        @remove-tag="(t: string) => assetStore.toggleTag(t)"
        @clear-keyword="assetStore.setKeyword('')"
        @clear-all="assetStore.resetAllFilters()"
      />

      <div v-if="libraries.length === 0 && !libraryStore.loading" class="lp-empty">
        <div class="lp-empty-text">当前工作区还没有素材库</div>
        <button v-if="canManageLibrary" class="btn-primary" @click="dialogOpen = true">
          <Plus :size="14" :stroke-width="1.5" />
          新建素材库
        </button>
      </div>

      <!-- refetch 期间保持显示旧数据，不闪白；仅在真正空数据且非 fetch 时显示空状态 -->
      <div
        v-if="assetListQuery.isLoading.value || (assetListQuery.isFetching.value && assets.length === 0)"
        class="lp-skeleton-wrap"
      >
        <AssetSkeleton :variant="viewMode" />
      </div>

      <div v-else-if="assetListQuery.isError.value" class="lp-error">
        加载失败:{{ (assetListQuery.error.value as Error)?.message }}
      </div>

      <AssetEmpty
        v-else-if="assets.length === 0"
        :is-trash="quickFilter === 'trash'"
        :show-upload="quickFilter !== 'trash'"
        @upload="batchUploadOpen = true"
      />

      <template v-else>
        <BatchActionBar
          :count="selectedIds.size"
          :ai-parsing="batchAiParsing"
          :downloading="batchDownloading"
          :mode="contextMenuMode"
          @clear="assetStore.clearSelection()"
          @ai-parse="onBatchAiParse"
          @delete="onBatchDelete"
          @move="openMoveDialog"
          @restore="onBatchRestore"
          @tag="onBatchTag"
          @download="onBatchDownload"
          @refer-script="onBatchReferScript"
          @permanent-delete="openPurgeSelectedConfirm"
        />

        <AssetGrid
          v-if="viewMode === 'grid'"
          :assets="assets"
          :selected-ids="selectedIds"
          @toggle-select="(id) => assetStore.toggleSelect(id)"
          @select="onSelectAsset"
          @open-detail="openDetail"
          @contextmenu="onCardContextMenu"
          @drag-start="onAssetDragStart"
        />
        <AssetWaterfall
          v-else-if="viewMode === 'waterfall'"
          :assets="assets"
          :selected-ids="selectedIds"
          @toggle-select="(id) => assetStore.toggleSelect(id)"
          @select="onSelectAsset"
          @open-detail="openDetail"
          @contextmenu="onCardContextMenu"
          @drag-start="onAssetDragStart"
        />
        <AssetList
          v-else
          :assets="assets"
          :selected-ids="selectedIds"
          @toggle-select="(id) => assetStore.toggleSelect(id)"
          @select="onSelectAsset"
          @open-detail="openDetail"
          @contextmenu="onCardContextMenu"
          @drag-start="onAssetDragStart"
        />
        <div v-if="total > pageSize" class="lp-pager">
          <button class="btn-secondary btn-sm" :disabled="page <= 1" @click="page--">
            上一页
          </button>
          <span class="lp-pager-num">{{ page }} / {{ totalPages }}</span>
          <button class="btn-secondary btn-sm" :disabled="page >= totalPages" @click="page++">
            下一页
          </button>
        </div>
      </template>
      </template>
    </section>

    <!-- 常驻右侧信息栏 -->
    <AssetInfoSidebar
      :asset="activeAsset"
      :folder-name="currentFolderName"
      :library-name="currentLibrary?.name ?? ''"
      :total-assets="total"
      :total-size="null"
    />

    <!-- 右键菜单 -->
    <AssetContextMenu
      :asset="ctxMenu?.asset ?? null"
      :x="ctxMenu?.x ?? 0"
      :y="ctxMenu?.y ?? 0"
      :visible="ctxMenu != null"
      :mode="contextMenuMode"
      @close="ctxMenu = null"
      @action="onCtxAction"
    />

    <!-- AI 生成脚本弹窗 -->
    <AiGenerateScriptDialog
      v-model:open="aiScriptGenOpen"
      :prefill-asset-ids="aiScriptGenAsset ? [String(aiScriptGenAsset.id)] : []"
      :asset-title="aiScriptGenAsset?.title"
      :asset-thumbnail-url="aiScriptGenAsset?.thumbnailUrl ?? undefined"
    />

    <BatchTagDialog
      v-model:open="batchTagOpen"
      :asset-ids="Array.from(selectedIds)"
      @done="onBatchTagDone"
    />
    <ReferToScriptDialog
      v-model:open="referScriptOpen"
      :asset-ids="Array.from(selectedIds)"
      @pick="onReferScriptPick"
    />
    <NewLibraryDialog :open="dialogOpen" @close="dialogOpen = false" @submit="onCreateLibrary" />
    <BatchUploadDialog
      :open="batchUploadOpen"
      :library-id="currentLibraryId"
      :default-folder-id="currentFolderId"
      :folders="folderTreeQuery.data.value ?? []"
      :initial-files="pendingFiles"
      @close="batchUploadOpen = false; pendingFiles = null"
      @done="onUploadDone"
    />
    <UrlImportDialog
      :open="urlImportOpen"
      :library-id="currentLibraryId"
      :default-folder-id="currentFolderId"
      :folders="folderTreeQuery.data.value ?? []"
      @close="urlImportOpen = false"
      @done="onUploadDone"
    />
    <p v-if="dialogError" class="lp-toast">{{ dialogError }}</p>
  </div>

  <!-- V28:AI 任务中心弹窗已迁到 GlobalHeader,LibraryPage 不再本地承载 -->

  <!-- 文件夹操作浮动菜单 -->
  <Teleport to="body">
    <div
      v-if="folderMenu"
      ref="folderMenuRef"
      class="fmenu"
      :style="{ left: folderMenu.x + 'px', top: folderMenu.y + 'px' }"
    >
      <div v-if="canManageFolder" class="fmenu-item" @click="folderMenu && openCreateChild(folderMenu.node)">
        <Plus :size="14" :stroke-width="1.5" />
        <span>新建子文件夹</span>
      </div>
      <div v-if="canManageFolder" class="fmenu-item" @click="folderMenu && openRename(folderMenu.node)">
        <Pencil :size="14" :stroke-width="1.5" />
        <span>重命名</span>
      </div>
      <div v-if="canManageFolder" class="fmenu-sep" />
      <div v-if="canManageFolder" class="fmenu-item fmenu-item-danger" @click="folderMenu && openDelete(folderMenu.node)">
        <Trash2 :size="14" :stroke-width="1.5" />
        <span>删除文件夹</span>
      </div>
    </div>
  </Teleport>

  <!-- 文件夹新建 / 重命名 Dialog -->
  <AppDialog
    :open="folderEdit != null"
    :title="folderEditTitle"
    size="sm"
    @update:open="(v) => !v && closeFolderEdit()"
  >
    <div class="fedit">
      <label class="fedit-label">文件夹名称</label>
      <input
        v-if="folderEdit"
        v-model="folderEdit.name"
        type="text"
        class="fedit-input"
        placeholder="例如:2026 春季素材"
        maxlength="64"
        @keyup.enter="submitFolderEdit"
      />
      <div v-if="folderEditError" class="fedit-error">{{ folderEditError }}</div>
    </div>
    <template #footer>
      <button class="btn-secondary" :disabled="folderEditSubmitting" @click="closeFolderEdit">
        取消
      </button>
      <button class="btn-primary" :disabled="folderEditSubmitting" @click="submitFolderEdit">
        {{ folderEditSubmitting ? '提交中…' : '确认' }}
      </button>
    </template>
  </AppDialog>

  <!-- 文件夹删除确认 Dialog -->
  <AppDialog
    :open="folderDelete != null"
    :title="folderDelete?.blocked ? '无法删除' : '删除文件夹'"
    size="sm"
    @update:open="(v) => !v && closeFolderDelete()"
  >
    <div v-if="folderDelete" class="fdel">
      <template v-if="folderDelete.blocked">
        <p class="fdel-msg">
          文件夹 <strong>{{ folderDelete.node.name }}</strong> 非空，不能删除。
        </p>
        <p class="fdel-hint">
          请先将其中的素材移动到其他位置，并删除所有子文件夹后再试。
        </p>
      </template>
      <template v-else>
        <p class="fdel-msg">
          确认删除空文件夹 <strong>{{ folderDelete.node.name }}</strong>？
        </p>
        <p class="fdel-hint">该操作不可撤销。</p>
      </template>
      <div v-if="folderDeleteError" class="fedit-error">{{ folderDeleteError }}</div>
    </div>
    <template #footer>
      <button class="btn-secondary" :disabled="folderDeleteSubmitting" @click="closeFolderDelete">
        {{ folderDelete?.blocked ? '知道了' : '取消' }}
      </button>
      <button
        v-if="folderDelete && !folderDelete.blocked"
        class="btn-danger"
        :disabled="folderDeleteSubmitting"
        @click="confirmFolderDelete"
      >
        {{ folderDeleteSubmitting ? '删除中…' : '确认删除' }}
      </button>
    </template>
  </AppDialog>

  <!-- 批量 AI 解析确认弹窗 -->
  <AppDialog
    :open="batchAiConfirmOpen"
    title="批量 AI 解析"
    :description="`已选择 ${batchAiSelected.length} 个素材,确认加入解析队列?`"
    size="md"
    @update:open="(v) => (batchAiConfirmOpen = v)"
  >
    <div class="bai-summary">
      <div class="bai-row bai-row-pending">
        <span class="bai-label">待加入队列</span>
        <span class="bai-num">{{ batchAiPending.length }}</span>
      </div>
      <div v-if="batchAiInProgress.length > 0" class="bai-row bai-row-progress">
        <span class="bai-label">解析中(跳过)</span>
        <span class="bai-num">{{ batchAiInProgress.length }}</span>
      </div>
      <div v-if="batchAiAlreadyDone.length > 0" class="bai-row bai-row-done">
        <span class="bai-label">已解析(跳过)</span>
        <span class="bai-num">{{ batchAiAlreadyDone.length }}</span>
      </div>

      <div v-if="batchAiAlreadyDone.length > 0" class="bai-list">
        <div class="bai-list-title">以下素材已解析,不会再次入队:</div>
        <ul class="bai-list-items">
          <li v-for="a in batchAiAlreadyDone.slice(0, 6)" :key="a.id">{{ a.title }}</li>
          <li v-if="batchAiAlreadyDone.length > 6" class="bai-list-more">
            等 {{ batchAiAlreadyDone.length }} 个
          </li>
        </ul>
      </div>

      <div v-if="batchAiPending.length === 0" class="bai-empty">
        所选素材均已解析或正在解析,无需重复触发。
      </div>
    </div>

    <template #footer>
      <button class="btn-secondary" :disabled="batchAiParsing" @click="batchAiConfirmOpen = false">
        取消
      </button>
      <button
        class="btn-primary"
        :disabled="batchAiParsing || batchAiPending.length === 0"
        @click="confirmBatchAiParse"
      >
        {{ batchAiParsing ? '提交中…' : `确认解析 ${batchAiPending.length} 个` }}
      </button>
    </template>
  </AppDialog>

  <!-- 素材软删确认 Dialog(单/多合一) -->
  <AppDialog
    :open="deleteConfirm != null"
    title="移至回收站"
    size="sm"
    @update:open="(v) => !v && closeDeleteConfirm()"
  >
    <div v-if="deleteConfirm" class="fdel">
      <p v-if="deleteConfirm.assets.length === 1" class="fdel-msg">
        确认将 <strong>{{ deleteConfirm.assets[0].title }}</strong> 移至回收站？
      </p>
      <p v-else class="fdel-msg">
        确认将 <strong>{{ deleteConfirm.assets.length }}</strong> 项素材移至回收站？
      </p>
      <p class="fdel-hint">回收站中的素材可随时恢复,30 天后将自动清理。</p>
      <div v-if="deleteError" class="fedit-error">{{ deleteError }}</div>
    </div>
    <template #footer>
      <button class="btn-secondary" :disabled="deleteSubmitting" @click="closeDeleteConfirm">
        取消
      </button>
      <button
        class="btn-danger"
        :disabled="deleteSubmitting"
        @click="confirmDelete"
      >
        {{ deleteSubmitting ? '处理中…' : '确认移至回收站' }}
      </button>
    </template>
  </AppDialog>

  <!-- 彻底删除(永久删除)确认 Dialog · 回收站专属 -->
  <AppDialog
    :open="purgeConfirm != null"
    :title="purgeConfirm?.mode === 'all' ? '清空回收站' : '彻底删除'"
    size="sm"
    @update:open="(v) => !v && closePurgeConfirm()"
  >
    <div v-if="purgeConfirm" class="fdel">
      <p v-if="purgeConfirm.mode === 'all'" class="fdel-msg">
        即将彻底删除回收站中全部 <strong>{{ purgeConfirm.count }}</strong> 项素材,
        <strong>包含原视频文件和所有相关数据</strong>。
      </p>
      <p v-else class="fdel-msg">
        即将彻底删除已选 <strong>{{ purgeConfirm.count }}</strong> 项素材,
        <strong>包含原视频文件和所有相关数据</strong>。
      </p>
      <p class="fdel-hint fdel-hint-danger">
        ⚠ 此操作<strong>不可撤销</strong>,删除后无法从回收站恢复。被成品引用的素材会自动跳过。
      </p>
      <div v-if="purgeError" class="fedit-error">{{ purgeError }}</div>
    </div>
    <template #footer>
      <button class="btn-secondary" :disabled="purgeSubmitting" @click="closePurgeConfirm">
        取消
      </button>
      <button
        class="btn-danger"
        :disabled="purgeSubmitting"
        @click="confirmPurge"
      >
        {{ purgeSubmitting ? '处理中…' : '确认彻底删除' }}
      </button>
    </template>
  </AppDialog>

  <!-- 素材重命名 Dialog -->
  <AppDialog
    :open="renameDialog != null"
    title="重命名素材"
    size="sm"
    @update:open="(v) => !v && closeRenameDialog()"
  >
    <div class="fedit">
      <label class="fedit-label">素材名称</label>
      <input
        v-if="renameDialog"
        v-model="renameDialog.name"
        type="text"
        class="fedit-input"
        placeholder="输入新名称"
        maxlength="200"
        @keyup.enter="submitRename"
      />
      <div v-if="renameError" class="fedit-error">{{ renameError }}</div>
    </div>
    <template #footer>
      <button class="btn-secondary" :disabled="renameSubmitting" @click="closeRenameDialog">
        取消
      </button>
      <button class="btn-primary" :disabled="renameSubmitting" @click="submitRename">
        {{ renameSubmitting ? '提交中…' : '确认' }}
      </button>
    </template>
  </AppDialog>

  <!-- 批量移动到文件夹 Dialog -->
  <AppDialog
    :open="moveDialog != null"
    title="移动到文件夹"
    :description="`将已选的 ${selectedIds.size} 项素材移动到:`"
    size="sm"
    @update:open="(v) => !v && closeMoveDialog()"
  >
    <div v-if="moveDialog" class="fedit">
      <label class="fedit-label">目标文件夹</label>
      <AppSelect
        v-model="moveDialog.targetFolderId"
        :options="folderOptions"
        placeholder="根目录(不属于任何文件夹)"
        size="md"
      />
      <div v-if="moveError" class="fedit-error">{{ moveError }}</div>
    </div>
    <template #footer>
      <button class="btn-secondary" :disabled="moveSubmitting" @click="closeMoveDialog">
        取消
      </button>
      <button class="btn-primary" :disabled="moveSubmitting" @click="submitMove">
        {{ moveSubmitting ? '移动中…' : '确认移动' }}
      </button>
    </template>
  </AppDialog>

  <!-- 简易 toast -->
  <Transition name="lp-toast-fade">
    <div v-if="toastMsg" class="lp-toast-bottom">{{ toastMsg }}</div>
  </Transition>
</template>

<style scoped>
.lp {
  display: flex;
  gap: var(--s-2);
  /* 填满 al-main 剩余高度，三栏各自内滚，不产生全局滚动 */
  height: calc(100vh - 52px - var(--s-6) * 2);
  padding: var(--s-2);
  position: relative;
  overflow: hidden;
}

.lp-drop-hint {
  position: absolute;
  inset: 0;
  z-index: 50;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--s-3);
  background: rgba(212, 175, 55, 0.08);
  border: 2.5px dashed var(--c-primary);
  border-radius: var(--r-xl);
  color: var(--c-primary);
  pointer-events: none;
}

.lp-drop-hint-text {
  font-size: var(--fs-17);
  font-weight: 600;
}

.drop-hint-enter-active,
.drop-hint-leave-active {
  transition: opacity 0.15s ease;
}
.drop-hint-enter-from,
.drop-hint-leave-to {
  opacity: 0;
}

.lp-side {
  width: 220px;
  min-width: 0;
  flex-shrink: 0;
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-2);
  display: grid;
  gap: var(--s-3);
  align-content: flex-start;
  overflow-y: auto;
  overflow-x: hidden;
}

.lp-side-bottom {
  margin-top: var(--s-2);
  padding-top: var(--s-3);
  border-top: 1px solid var(--c-border);
}

.lp-trash-entry {
  width: 100%;
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  font-size: var(--fs-13);
  color: var(--c-text-2);
  text-align: left;
  transition: background var(--dur-fast), color var(--dur-fast);
}

.lp-trash-entry:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}

.lp-trash-active {
  background: var(--c-danger-bg, rgba(239, 68, 68, 0.1));
  color: var(--c-danger, #ef4444);
  font-weight: 600;
}

.lp-trash-label {
  flex: 1;
}

.lp-trash-count {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  background: rgba(0, 0, 0, 0.06);
  padding: 1px 6px;
  border-radius: 8px;
  font-variant-numeric: tabular-nums;
}

.lp-trash-active .lp-trash-count {
  background: var(--c-danger, #ef4444);
  color: #fff;
}

.lp-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  overflow-y: auto;
}

.lp-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-3);
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: 10px var(--s-3);
}

.lp-head-left {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  min-width: 0;
  flex: 1;
}

.lp-title {
  font-size: var(--fs-17);
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.01em;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  min-width: 0;
}

.lp-keyword-wrap {
  position: relative;
  margin-left: auto;
  width: 200px;
  max-width: 36%;
}

.lp-keyword-icon {
  position: absolute;
  left: var(--s-2);
  top: 50%;
  transform: translateY(-50%);
  color: var(--c-text-3);
}

.lp-keyword-input {
  width: 100%;
  height: 30px;
  padding: 0 var(--s-3) 0 28px;
  background: var(--c-surface-2);
  border: 1px solid transparent;
  border-radius: var(--r-md);
  font-size: var(--fs-12);
  color: var(--c-text);
  font-family: inherit;
  transition: all var(--dur-fast);
}

.lp-keyword-input:focus {
  outline: none;
  background: var(--c-surface);
  border-color: var(--c-primary);
  box-shadow: var(--sh-focus);
}

.lp-keyword-input::placeholder {
  color: var(--c-text-3);
}

.lp-count {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  flex-shrink: 0;
  white-space: nowrap;
}

.lp-head-right {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  flex-shrink: 0;
}

.lp-icon-btn {
  width: 32px;
  height: 32px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: var(--r-md);
  border: 1px solid var(--c-border);
  background: var(--c-surface);
  color: var(--c-text-2);
  cursor: pointer;
  transition: all var(--dur-fast);
  padding: 0;
}

.lp-icon-btn:hover {
  color: var(--c-primary);
  border-color: var(--c-primary);
  background: var(--c-primary-bg);
}

.lp-icon-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.lp-icon-btn:disabled:hover {
  color: var(--c-text-2);
  border-color: var(--c-border);
  background: var(--c-surface);
}

.lp-sort {
  min-width: 120px;
}

.lp-empty-trash-btn {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  height: 28px;
  padding: 0 var(--s-3);
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-danger);
  background: var(--c-surface);
  border: 1px solid var(--c-border-2);
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: all var(--dur-fast);
  white-space: nowrap;
}
.lp-empty-trash-btn:hover:not(:disabled) {
  border-color: var(--c-danger);
  background: var(--c-danger-bg);
}
.lp-empty-trash-btn:disabled {
  color: var(--c-text-3);
  opacity: 0.6;
  cursor: not-allowed;
}

.lp-view-trigger {
  width: auto;
  padding: 0 var(--s-2);
  gap: 2px;
}

.lp-view-chevron {
  color: var(--c-text-3);
}

.lp-empty {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-12) var(--s-8);
  text-align: center;
  display: grid;
  gap: var(--s-4);
  justify-items: center;
}

.lp-empty-text {
  font-size: var(--fs-14);
  color: var(--c-text-2);
}

.lp-skeleton-wrap {
  padding: var(--s-1) 0 var(--s-4);
}

.lp-error {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  padding: var(--s-6);
  font-size: var(--fs-13);
  color: var(--c-danger);
  border-left: 3px solid var(--c-danger);
}

.lp-pager {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: var(--s-3);
  font-size: var(--fs-13);
  color: var(--c-text-2);
}

.lp-pager-num {
  font-variant-numeric: tabular-nums;
}

.fmenu {
  position: fixed;
  z-index: 999;
  min-width: 180px;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-4);
  padding: var(--s-1) 0;
  font-size: var(--fs-13);
  color: var(--c-text);
}
.fmenu-item {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-2) var(--s-3);
  cursor: pointer;
  transition: background var(--dur-fast);
}
.fmenu-item:hover {
  background: var(--c-primary-bg);
  color: var(--c-primary);
}
.fmenu-item-danger {
  color: var(--c-danger);
}
.fmenu-item-danger:hover {
  background: var(--c-danger-bg);
  color: var(--c-danger);
}
.fmenu-sep {
  height: 1px;
  background: var(--c-border);
  margin: var(--s-1) 0;
}

.fedit {
  display: grid;
  gap: var(--s-2);
}
.fedit-label {
  font-size: var(--fs-12);
  color: var(--c-text-2);
}
.fedit-input {
  width: 100%;
  height: 36px;
  padding: 0 var(--s-3);
  border-radius: var(--r-md);
  border: 1px solid var(--c-border);
  background: var(--c-surface);
  font-size: var(--fs-14);
  color: var(--c-text);
  transition: border-color var(--dur-fast);
}
.fedit-input:focus {
  outline: none;
  border-color: var(--c-primary);
}
.fedit-error {
  font-size: var(--fs-12);
  color: var(--c-danger);
}

.fdel {
  display: grid;
  gap: var(--s-2);
}
.fdel-msg {
  font-size: var(--fs-14);
  color: var(--c-text);
  margin: 0;
}
.fdel-hint {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  margin: 0;
}
.fdel-hint-danger {
  color: var(--c-danger);
  background: var(--c-danger-bg);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  border: 1px solid rgba(217, 59, 48, 0.25);
}

.bai-summary {
  display: grid;
  gap: var(--s-3);
}

.bai-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--s-3) var(--s-4);
  border-radius: var(--r-md);
  border: 1px solid var(--c-border);
  background: var(--c-surface);
}

.bai-row-pending {
  border-color: var(--c-primary);
  background: var(--c-primary-bg);
}

.bai-label {
  font-size: var(--fs-13);
  color: var(--c-text-2);
}

.bai-row-pending .bai-label {
  color: var(--c-primary);
  font-weight: 600;
}

.bai-num {
  font-size: var(--fs-17);
  font-weight: 700;
  color: var(--c-text);
  font-variant-numeric: tabular-nums;
}

.bai-row-pending .bai-num {
  color: var(--c-primary);
}

.bai-list {
  margin-top: var(--s-1);
  padding: var(--s-3) var(--s-4);
  border-radius: var(--r-md);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
}

.bai-list-title {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  margin-bottom: var(--s-2);
}

.bai-list-items {
  list-style: none;
  padding: 0;
  margin: 0;
  display: grid;
  gap: var(--s-1);
}

.bai-list-items li {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.bai-list-more {
  color: var(--c-text-3) !important;
  font-style: italic;
}

.bai-empty {
  font-size: var(--fs-13);
  color: var(--c-text-3);
  text-align: center;
  padding: var(--s-2) 0;
}

.lp-toast {
  position: fixed;
  bottom: var(--s-4);
  left: var(--s-4);
  z-index: 50;
  font-size: var(--fs-12);
  color: var(--c-danger);
  background: var(--c-danger-bg);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  border-left: 3px solid var(--c-danger);
}

.lp-toast-bottom {
  position: fixed;
  left: 50%;
  bottom: var(--s-6);
  transform: translateX(-50%);
  z-index: 120;
  background: var(--c-text);
  color: #fff;
  font-size: var(--fs-13);
  padding: var(--s-2) var(--s-4);
  border-radius: var(--r-md);
  box-shadow: var(--sh-3);
  pointer-events: none;
}

.lp-toast-fade-enter-active,
.lp-toast-fade-leave-active {
  transition: opacity var(--dur-default) var(--ease-default),
              transform var(--dur-default) var(--ease-default);
}
.lp-toast-fade-enter-from,
.lp-toast-fade-leave-to {
  opacity: 0;
  transform: translate(-50%, 8px);
}

/* ═══════════════ 小屏适配 ═══════════════ */
@media (max-width: 1366px) {
  .lp-side { width: 196px; }
  .lp :deep(.ais) { width: 220px; }
  .lp-keyword-wrap { width: 180px; }
}

@media (max-width: 1280px) {
  .lp { padding: var(--s-1); gap: var(--s-2); }
  .lp-side { width: 180px; }
  .lp :deep(.ais) { width: 208px; }
  .lp-keyword-wrap { width: 160px; max-width: 32%; }
  .lp-head { padding: 8px var(--s-3); }
}
</style>
