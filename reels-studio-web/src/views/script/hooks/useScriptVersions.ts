import { computed, ref, watch, type ComputedRef } from 'vue'
import { useQuery } from '@tanstack/vue-query'

import { getScriptVersions, getScriptVersion, updateScript } from '@/api/script'
import type { ScriptDetailDTO } from '@/types/script'

/**
 * 脚本版本历史 composable · S1 从 ScriptEditorPage 抽出
 *
 * 职责:
 * - 两个 useQuery:列表 + 选中项详情
 * - restoreVersion() 把某个版本的 shots 写回当前脚本(走 autoSave=true 不产生新快照)
 * - 面板关闭时自动清 selectedVersionId
 *
 * 组件只要绑定 showVersionHistory 到 AppDialog 的 v-model:open 即可。
 */
export function useScriptVersions(options: {
  scriptId: ComputedRef<number>
  scriptData: ComputedRef<ScriptDetailDTO | undefined>
  isDraftEditable: ComputedRef<boolean>
  refetchScript: () => Promise<unknown>
}) {
  const { scriptId, scriptData, isDraftEditable, refetchScript } = options

  const showVersionHistory = ref(false)
  const selectedVersionId = ref<number | null>(null)
  const restoring = ref(false)

  const { data: versionsData, isLoading: versionsLoading } = useQuery({
    queryKey: computed(() => ['script-versions', scriptId.value, showVersionHistory.value]),
    queryFn: () =>
      showVersionHistory.value
        ? getScriptVersions(scriptId.value).then((r) => r.data.data)
        : Promise.resolve(null),
    enabled: computed(() => showVersionHistory.value),
  })

  const { data: versionDetail, isLoading: versionDetailLoading } = useQuery({
    queryKey: computed(() => ['script-version-detail', scriptId.value, selectedVersionId.value]),
    queryFn: () =>
      selectedVersionId.value != null
        ? getScriptVersion(scriptId.value, selectedVersionId.value).then((r) => r.data.data)
        : Promise.resolve(null),
    enabled: computed(() => selectedVersionId.value != null),
    staleTime: 60_000,
  })

  // 关闭面板时清选中,下次打开从空态开始
  watch(showVersionHistory, (v) => {
    if (!v) selectedVersionId.value = null
  })

  async function restoreVersion() {
    const ver = versionDetail.value
    if (!ver || !isDraftEditable.value) return
    restoring.value = true
    try {
      await updateScript(scriptId.value, {
        title: scriptData.value?.title ?? '',
        shots: ver.shots,
        autoSave: true,
      })
      await refetchScript()
      showVersionHistory.value = false
    } finally {
      restoring.value = false
    }
  }

  return {
    showVersionHistory,
    selectedVersionId,
    restoring,
    versionsData,
    versionsLoading,
    versionDetail,
    versionDetailLoading,
    restoreVersion,
  }
}
