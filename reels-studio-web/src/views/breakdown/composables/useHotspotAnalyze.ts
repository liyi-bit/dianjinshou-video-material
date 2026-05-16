import { computed, ref, watch } from 'vue'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import {
  createHotspot,
  deleteHotspot,
  getActiveHotspotTask,
  getHotspotTask,
  listHotspots,
  startHotspotAnalyze,
  updateHotspot,
  type HotspotTaskVo,
  type HotspotUpsertRequest,
  type HotspotVo,
} from '@/api/breakdown'
import { useTaskCenterStore } from '@/stores/taskCenter'

/**
 * P05 拉片工作台 · AI 爆点分析 + 爆点 CRUD。
 *
 * 状态恢复:assetId 变化时先 GET active-task,若后端已有活跃任务(或最近一条失败任务),
 * 就把 taskId 写进来让轮询接管。这样跨页面/刷新都能恢复"分析中 / 失败"大态。
 */
export function useHotspotAnalyze(assetId: () => number | null) {
  const queryClient = useQueryClient()
  const taskCenter = useTaskCenterStore()
  const taskId = ref<string | null>(null)
  const startError = ref<string | null>(null)
  const starting = ref(false)
  const mutating = ref(false)

  // 爆点列表 query
  const hotspotsQ = useQuery({
    queryKey: ['breakdown-hotspots', assetId],
    enabled: computed(() => assetId() != null),
    queryFn: async () => {
      const id = assetId()
      if (id == null) return [] as HotspotVo[]
      const res = await listHotspots(id)
      return res.data.data ?? []
    },
    staleTime: 0,
  })

  // 活跃任务 hydrate —— 路由进入或 assetId 变化时拉一次
  const activeQ = useQuery({
    queryKey: ['breakdown-active-task', assetId],
    enabled: computed(() => assetId() != null),
    queryFn: async () => {
      const id = assetId()
      if (id == null) return null
      const res = await getActiveHotspotTask(id)
      return res.data.data ?? null
    },
    staleTime: 0,
  })

  // active-task 返回后 hydrate taskId,让 taskQ 接管轮询
  watch(
    () => activeQ.data.value as HotspotTaskVo | null | undefined,
    (t) => {
      if (t && t.taskId && !taskId.value) {
        taskId.value = t.taskId
      }
    },
  )

  // 任务进度 query
  const taskQ = useQuery({
    queryKey: ['hotspot-task', taskId],
    enabled: computed(() => taskId.value != null),
    queryFn: async () => {
      if (!taskId.value) return null
      const res = await getHotspotTask(taskId.value)
      return res.data.data
    },
    refetchInterval: (query) => {
      const t = query.state.data as HotspotTaskVo | null | undefined
      if (!t) return 3_000
      if (t.status === 'completed' || t.status === 'failed') return false
      return 3_000
    },
    staleTime: 0,
  })

  // 任务完成时拉新列表
  watch(
    () => taskQ.data.value as HotspotTaskVo | null | undefined,
    (t) => {
      if (t && t.status === 'completed') {
        queryClient.invalidateQueries({ queryKey: ['breakdown-hotspots', assetId] })
      }
    },
  )

  // assetId 变化时重置本地 taskId,避免串台
  watch(
    () => assetId(),
    () => {
      taskId.value = null
      startError.value = null
    },
  )

  async function start(opts?: { startMs?: number; endMs?: number; keepExisting?: boolean }) {
    const id = assetId()
    if (id == null) return
    starting.value = true
    startError.value = null
    try {
      const res = await startHotspotAnalyze(id, opts)
      taskId.value = res.data.data.taskId
      // 立刻失效 active-task query,让 hydrate 数据同步
      await queryClient.invalidateQueries({ queryKey: ['breakdown-active-task', assetId] })
      // V28:触发后弹出任务中心并跳到爆款解析 tab
      taskCenter.open('hotspot')
    } catch (err) {
      const msg = (err as { message?: string })?.message || '触发失败'
      startError.value = msg
    } finally {
      starting.value = false
    }
  }

  async function createManual(req: HotspotUpsertRequest): Promise<HotspotVo | null> {
    const id = assetId()
    if (id == null) return null
    mutating.value = true
    try {
      const res = await createHotspot(id, req)
      await queryClient.invalidateQueries({ queryKey: ['breakdown-hotspots', assetId] })
      return res.data.data ?? null
    } finally {
      mutating.value = false
    }
  }

  async function patchHotspot(hotspotId: string, req: HotspotUpsertRequest): Promise<HotspotVo | null> {
    mutating.value = true
    try {
      const res = await updateHotspot(hotspotId, req)
      await queryClient.invalidateQueries({ queryKey: ['breakdown-hotspots', assetId] })
      return res.data.data ?? null
    } finally {
      mutating.value = false
    }
  }

  async function removeHotspot(hotspotId: string) {
    mutating.value = true
    try {
      await deleteHotspot(hotspotId)
      await queryClient.invalidateQueries({ queryKey: ['breakdown-hotspots', assetId] })
    } finally {
      mutating.value = false
    }
  }

  const status = computed(
    () => (taskQ.data.value as HotspotTaskVo | null | undefined)?.status ?? null,
  )
  const progress = computed(
    () => (taskQ.data.value as HotspotTaskVo | null | undefined)?.progress ?? 0,
  )
  const progressMessage = computed(
    () => (taskQ.data.value as HotspotTaskVo | null | undefined)?.progressMessage ?? '',
  )
  const errorMessage = computed(
    () => (taskQ.data.value as HotspotTaskVo | null | undefined)?.errorMessage ?? startError.value,
  )
  const rangeStartMs = computed(
    () => (taskQ.data.value as HotspotTaskVo | null | undefined)?.rangeStartMs ?? null,
  )
  const rangeEndMs = computed(
    () => (taskQ.data.value as HotspotTaskVo | null | undefined)?.rangeEndMs ?? null,
  )
  const isRunning = computed(() => status.value === 'pending' || status.value === 'running')

  return {
    hotspots: computed(() => (hotspotsQ.data.value as HotspotVo[] | undefined) ?? []),
    hotspotsLoading: computed(() => hotspotsQ.isLoading.value),
    start,
    starting,
    status,
    progress,
    progressMessage,
    errorMessage,
    rangeStartMs,
    rangeEndMs,
    isRunning,
    createManual,
    patchHotspot,
    removeHotspot,
    mutating,
  }
}
