<script setup lang="ts">
/**
 * P05 · 待拉片队列
 * 数据来源：
 *   1. listAssets(quickFilter: 'pending_review') — 素材库中标记为「待拉片」的素材
 *   2. currentAssetId — 当前正在拉片的素材（若不在待拉片列表中也始终置顶显示）
 */
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { useQuery } from '@tanstack/vue-query'
import { Video, Loader2 } from 'lucide-vue-next'
import { listAssets } from '@/api/asset'
import { useLibraryStore } from '@/stores/library'
import { formatDuration } from '@/utils/format'

const props = defineProps<{
  /** 当前正在拉片的素材 ID */
  currentAssetId: number | null
  /** 当前素材的完整详情（来自 detailQ），用于显示标题 */
  currentAsset?: { id: number; title?: string; duration?: number | null } | null
}>()

const router = useRouter()
const libraryStore = useLibraryStore()

const libraryId = computed(() => libraryStore.currentLibraryId)

const queueQ = useQuery({
  queryKey: computed(() => ['breakdown-pending-queue', libraryId.value]),
  enabled: computed(() => libraryId.value != null),
  queryFn: async () => {
    const id = libraryId.value
    if (id == null) return []
    const res = await listAssets({ libraryId: id, quickFilter: 'pending_review', size: 100 })
    return res.data.data?.items ?? []
  },
  staleTime: 30_000,
  refetchInterval: 60_000,
})

const pendingList = computed(() => queueQ.data.value ?? [])

/** 排除当前 asset 的其余待拉片列表 */
const otherPending = computed(() =>
  pendingList.value.filter((a) => a.id !== props.currentAssetId)
)

/** 总数 */
const totalCount = computed(() => {
  return otherPending.value.length + 1 // +1 是当前素材
})

function goBreakdown(assetId: number) {
  if (assetId === props.currentAssetId) return
  router.push({ name: 'breakdown', params: { assetId: String(assetId) } })
}
</script>

<template>
  <aside class="pq-root">
    <header class="pq-head">
      <span class="pq-title">待拉片</span>
      <span class="pq-count">{{ totalCount }}</span>
    </header>

    <div class="pq-scroll">
      <!-- 加载中 -->
      <div v-if="queueQ.isLoading.value" class="pq-loading">
        <Loader2 :size="16" :stroke-width="1.5" class="pq-spinner" />
        <span>加载中…</span>
      </div>

      <template v-else>
        <!-- 当前正在拉片的素材（始终置顶显示） -->
        <div
          v-if="currentAssetId != null"
          class="pq-item pq-item-active"
        >
          <div class="pq-thumb">
            <Video :size="20" :stroke-width="1.5" />
          </div>
          <div class="pq-info">
            <div class="pq-name">
              {{ currentAsset?.title ?? `素材 #${currentAssetId}` }}
            </div>
            <div class="pq-meta">
              {{
                currentAsset?.duration != null
                  ? formatDuration(currentAsset.duration)
                  : '当前拉片中'
              }}
            </div>
          </div>
        </div>

        <!-- 其余待拉片列表 -->
        <div
          v-for="asset in otherPending"
          :key="asset.id"
          class="pq-item"
          @click="goBreakdown(asset.id)"
        >
          <div class="pq-thumb pq-thumb-img">
            <img v-if="asset.thumbnailUrl" :src="asset.thumbnailUrl" :alt="asset.title" class="pq-thumb-cover" />
            <Video v-else :size="18" :stroke-width="1.5" class="pq-thumb-fallback" />
          </div>
          <div class="pq-info">
            <div class="pq-name">{{ asset.title }}</div>
            <div class="pq-meta">{{ asset.duration ? formatDuration(asset.duration) : '—' }}</div>
          </div>
        </div>

        <!-- 空态（无当前 asset 且列表为空） -->
        <div v-if="currentAssetId == null && otherPending.length === 0" class="pq-empty">
          暂无待拉片素材
        </div>
      </template>
    </div>
  </aside>
</template>

<style scoped>
.pq-root {
  display: flex;
  flex-direction: column;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  min-height: 0;
  overflow: hidden;
}
.pq-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--s-3);
  border-bottom: 1px solid var(--c-border);
  flex-shrink: 0;
}
.pq-title {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
}
.pq-count {
  font-size: var(--fs-11);
  font-family: var(--font-mono);
  color: var(--c-primary);
  background: var(--c-primary-bg);
  padding: 2px var(--s-2);
  border-radius: var(--r-sm);
}
.pq-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: var(--s-2);
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
}
.pq-loading {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-3);
  font-size: var(--fs-12);
  color: var(--c-text-3);
}
.pq-spinner {
  animation: spin 1s linear infinite;
  flex-shrink: 0;
}
@keyframes spin { to { transform: rotate(360deg); } }

.pq-item {
  display: flex;
  gap: var(--s-2);
  padding: var(--s-2);
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: background var(--dur-fast) var(--ease-default);
}
.pq-item:hover { background: var(--c-bg); }
.pq-item-active {
  background: var(--c-primary-bg);
  border: 1px solid var(--c-primary);
  cursor: default;
}
.pq-item-active:hover { background: var(--c-primary-bg); }

.pq-thumb {
  width: 56px;
  height: 56px;
  flex-shrink: 0;
  border-radius: var(--r-sm);
  background: linear-gradient(135deg, var(--c-purple), var(--c-pink));
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}
.pq-thumb-img {
  background: var(--c-bg);
}
.pq-thumb-cover {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.pq-thumb-fallback {
  color: var(--c-text-3);
}

.pq-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 2px;
}
.pq-name {
  font-size: var(--fs-12);
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.pq-meta {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-family: var(--font-mono);
}

.pq-empty {
  padding: var(--s-4) var(--s-3);
  font-size: var(--fs-12);
  color: var(--c-text-3);
  text-align: center;
}
</style>
