import { computed, type Ref } from 'vue'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import {
  createHotspotComment,
  deleteHotspotComment,
  listHotspotComments,
  updateHotspotComment,
  type HotspotCommentVo,
} from '@/api/breakdown'

/**
 * 管理单个爆点下的评论列表。enabled 控制是否开启查询 —— 组件折叠时不必拉数据。
 */
export function useHotspotComments(hotspotId: Ref<string | null>, enabled: Ref<boolean>) {
  const queryClient = useQueryClient()
  const key = computed(() => ['hotspot-comments', hotspotId.value])

  const q = useQuery({
    queryKey: key,
    enabled: computed(() => enabled.value && hotspotId.value != null),
    queryFn: async () => {
      const id = hotspotId.value
      if (id == null) return [] as HotspotCommentVo[]
      const res = await listHotspotComments(id)
      return res.data.data ?? []
    },
    staleTime: 0,
  })

  async function create(content: string): Promise<HotspotCommentVo | null> {
    const id = hotspotId.value
    if (id == null || !content.trim()) return null
    const res = await createHotspotComment(id, { content: content.trim() })
    await queryClient.invalidateQueries({ queryKey: key.value })
    return res.data.data ?? null
  }

  async function update(commentId: string, content: string): Promise<HotspotCommentVo | null> {
    if (!content.trim()) return null
    const res = await updateHotspotComment(commentId, { content: content.trim() })
    await queryClient.invalidateQueries({ queryKey: key.value })
    return res.data.data ?? null
  }

  async function remove(commentId: string) {
    await deleteHotspotComment(commentId)
    await queryClient.invalidateQueries({ queryKey: key.value })
  }

  return {
    comments: computed(() => (q.data.value as HotspotCommentVo[] | undefined) ?? []),
    loading: computed(() => q.isLoading.value),
    create,
    update,
    remove,
  }
}
