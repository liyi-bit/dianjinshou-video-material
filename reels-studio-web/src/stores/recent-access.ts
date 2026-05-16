import { defineStore } from 'pinia'
import { ref } from 'vue'

/**
 * 最近访问 store · TASK-M1-018 UX-05
 *
 * 来源:v3.5 终版 3221-3235 行 + 原型图 4487-4509 行
 * 范围:纯 fe localStorage,零 be 依赖。记录最近访问的素材 / 脚本 / 审核。
 *
 * 埋点位置(Step 2+ 接入):
 *   - AssetDetailPanel 打开:addRecent({type:'asset', id, title, link})
 *   - M2 ScriptEditor 打开:addRecent({type:'script', ...})
 *   - M2 ReviewPanel 打开:addRecent({type:'review', ...})
 *
 * 按 workspace 分桶存储,切换 workspace 后最近访问也切换。
 */

export type RecentType = 'asset' | 'script' | 'review'

export const RECENT_TYPE_LABELS: Record<RecentType, string> = {
  asset: '素材',
  script: '脚本',
  review: '审核',
}

export interface RecentItem {
  type: RecentType
  id: number | string
  title: string
  link: string
  visitedAt: number // Date.now() 毫秒时间戳
}

const MAX_ITEMS = 5

// 按 workspace 分桶,key = `recent-access:${workspaceId}`
function storageKey(workspaceId: number | null): string {
  return `recent-access:${workspaceId ?? 'none'}`
}

function loadFromStorage(workspaceId: number | null): RecentItem[] {
  try {
    const raw = localStorage.getItem(storageKey(workspaceId))
    if (!raw) return []
    const parsed = JSON.parse(raw) as RecentItem[]
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
}

function saveToStorage(workspaceId: number | null, items: RecentItem[]) {
  try {
    localStorage.setItem(storageKey(workspaceId), JSON.stringify(items))
  } catch {
    // 存储失败(quota 等)静默降级,不影响业务
  }
}

export const useRecentAccessStore = defineStore('recent-access', () => {
  // 当前 workspace 的最近访问列表
  const items = ref<RecentItem[]>([])
  // 当前关联的 workspaceId,切换时重载
  const boundWorkspaceId = ref<number | null>(null)

  /**
   * 绑定到某 workspace,并从 localStorage 重载列表。
   * 通常在 workspace-select 切换 + AppLayout 挂载时调用。
   */
  function bindWorkspace(workspaceId: number | null) {
    boundWorkspaceId.value = workspaceId
    items.value = loadFromStorage(workspaceId)
  }

  /**
   * 添加一次访问记录。同类型 + 同 id 去重(移到顶部刷新时间)。
   * 超过 MAX_ITEMS 截断。
   */
  function addRecent(item: Omit<RecentItem, 'visitedAt'>) {
    const next: RecentItem = { ...item, visitedAt: Date.now() }
    const filtered = items.value.filter(
      (x) => !(x.type === item.type && x.id === item.id),
    )
    items.value = [next, ...filtered].slice(0, MAX_ITEMS)
    saveToStorage(boundWorkspaceId.value, items.value)
  }

  /**
   * 清空当前 workspace 的最近访问。
   */
  function clear() {
    items.value = []
    saveToStorage(boundWorkspaceId.value, [])
  }

  return {
    items,
    bindWorkspace,
    addRecent,
    clear,
  }
})
