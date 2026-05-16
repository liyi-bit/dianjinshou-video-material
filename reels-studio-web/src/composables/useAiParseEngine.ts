import { computed, ref, watch } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { listAiParseEngines, type AiVisionEngine } from '@/api/asset-ai-parse'

const STORAGE_KEY = 'reels.aiParseEngine.last'

/**
 * M2 · AI 解析引擎选择 composable
 *
 * - 拉取后端 GET /ai-parse/engines 得到可选引擎列表(只拉一次,多页共享)
 * - 默认选中后端第一个 available 的引擎,或 localStorage 记忆
 * - 选择变化自动写 localStorage,下次打开恢复
 */
export function useAiParseEngine() {
  const query = useQuery({
    queryKey: ['ai-parse-engines'],
    queryFn: async () => {
      const res = await listAiParseEngines()
      return res.data.data
    },
    staleTime: 5 * 60 * 1000,
  })

  const engines = computed<AiVisionEngine[]>(() => query.data.value ?? [])
  const loading = computed(() => query.isLoading.value)

  const selectedCode = ref<string>(loadPersisted())

  // engines 加载完成后:若当前 selected 未列出或不可用,回退到第一个 available
  watch(engines, (list) => {
    if (list.length === 0) return
    const found = list.find((e) => e.code === selectedCode.value)
    if (!found || !found.available) {
      const firstAvailable = list.find((e) => e.available)
      selectedCode.value = firstAvailable ? firstAvailable.code : list[0].code
    }
  }, { immediate: true })

  watch(selectedCode, (v) => {
    if (v) localStorage.setItem(STORAGE_KEY, v)
  })

  const selectedEngine = computed<AiVisionEngine | null>(() => {
    return engines.value.find((e) => e.code === selectedCode.value) ?? null
  })

  return {
    engines,
    loading,
    selectedCode,
    selectedEngine,
  }
}

function loadPersisted(): string {
  try {
    return localStorage.getItem(STORAGE_KEY) ?? ''
  } catch {
    return ''
  }
}

/** 仅读取当前用户上次选择的引擎 code(不启动 query),用于纯发请求场景。 */
export function getPersistedAiEngine(): string | undefined {
  const v = loadPersisted()
  return v || undefined
}
