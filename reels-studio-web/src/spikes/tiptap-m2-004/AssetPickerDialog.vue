<script setup lang="ts">
/**
 * AssetPickerDialog · 素材选择器弹窗 · Spike PoC
 *
 * 范围:
 *   - 真接 library + asset API(验证 M1 Library 可作为 M2 Script 的素材来源)
 *   - useQuery listLibraries → 默认取第一条 library(PoC 简化,不做 library 切换)
 *   - useQuery listAssets 按 libraryId + page/size 拉列表
 *   - 每页 24 条,缩略图 grid 展示,单选 + 底部确认
 *
 * 不在本 spike 范围:
 *   - library 切换器(M2-Sprint1 正式实装加)
 *   - 文件夹树(复用 LibraryPage 组件,M2-Sprint1 加)
 *   - 搜索框 / 过滤器 / 排序(M2-Sprint1 加)
 *   - 视频预览(只缩略图)
 *   - 多选(M2 script 支持一个分镜引用多个 asset,但 PoC 只验证单选路径)
 */
import { computed, ref, watch } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { Film, Loader2, AlertTriangle, Inbox, Check } from 'lucide-vue-next'
import AppDialog from '@/components/primitives/AppDialog.vue'
import { listLibraries } from '@/api/library'
import { listAssets } from '@/api/asset'
import type { AssetListItemDTO } from '@/types/asset'
import type { AssetRefAttrs } from './AssetRefNode'

interface Props {
  open: boolean
}

const props = defineProps<Props>()

const emit = defineEmits<{
  (e: 'update:open', v: boolean): void
  (e: 'pick', attrs: AssetRefAttrs): void
}>()

// ===== library 查询(PoC 只取 default / 第一条)=====
const librariesQ = useQuery({
  queryKey: ['spike-libraries'] as const,
  queryFn: async () => (await listLibraries()).data.data,
  enabled: computed(() => props.open),
  staleTime: 60_000,
})

const defaultLibraryId = computed<number | null>(() => {
  const libs = librariesQ.data.value
  if (!libs || libs.length === 0) return null
  // 优先 type='team' 的库,否则第一条
  const team = libs.find((l) => l.accessType === 'team')
  return (team ?? libs[0]).id
})

// ===== asset 列表查询 =====
const page = ref(1)
const pageSize = 24

const assetsQ = useQuery({
  queryKey: ['spike-assets', defaultLibraryId, page] as const,
  queryFn: async () => {
    const libId = defaultLibraryId.value
    if (libId == null) return { items: [], total: 0, page: 1, pageSize }
    const res = await listAssets({
      libraryId: libId,
      page: page.value,
      size: pageSize,
      sort: 'createdAt:desc',
    })
    return res.data.data
  },
  enabled: computed(() => props.open && defaultLibraryId.value != null),
  staleTime: 15_000,
})

// ===== 选中状态 =====
const selectedId = ref<number | null>(null)

// dialog 重新打开时重置选中 + page(避免残留)
watch(
  () => props.open,
  (next) => {
    if (next) {
      selectedId.value = null
      page.value = 1
    }
  },
)

const selectedAsset = computed<AssetListItemDTO | null>(() => {
  if (selectedId.value == null) return null
  return assetsQ.data.value?.items.find((a) => a.id === selectedId.value) ?? null
})

// ===== 操作 =====
function onSelect(a: AssetListItemDTO) {
  selectedId.value = a.id
}

function onConfirm() {
  const a = selectedAsset.value
  if (!a) return
  const attrs: AssetRefAttrs = {
    assetId: a.id,
    assetCode: a.assetId,
    title: a.title,
    thumbnailUrl: a.thumbnailUrl,
    duration: Number.isFinite(a.duration) ? a.duration : null,
    format: a.format ?? null,
  }
  emit('pick', attrs)
  emit('update:open', false)
}

function onCancel() {
  emit('update:open', false)
}

function onOpenChange(v: boolean) {
  emit('update:open', v)
}

function durationText(d: number | null): string {
  if (d == null || !Number.isFinite(d) || d <= 0) return ''
  if (d < 60) return `${d.toFixed(0)}s`
  const m = Math.floor(d / 60)
  const s = Math.round(d % 60)
  return `${m}:${String(s).padStart(2, '0')}`
}
</script>

<template>
  <AppDialog
    :open="props.open"
    title="选择素材"
    description="从当前工作区的默认素材库挑选一个素材,插入到当前分镜的素材引用槽位"
    size="lg"
    @update:open="onOpenChange"
  >
    <div class="ap">
      <div v-if="librariesQ.isPending.value || assetsQ.isPending.value" class="ap-state">
        <Loader2 :size="20" :stroke-width="1.5" class="ap-spin" />
        <span>加载素材中…</span>
      </div>

      <div v-else-if="librariesQ.isError.value || assetsQ.isError.value" class="ap-state">
        <AlertTriangle :size="20" :stroke-width="1.5" />
        <span>加载失败,请稍后重试</span>
      </div>

      <div v-else-if="!defaultLibraryId" class="ap-state">
        <Inbox :size="24" :stroke-width="1.5" />
        <span>当前工作区尚无素材库</span>
      </div>

      <div
        v-else-if="!assetsQ.data.value || assetsQ.data.value.items.length === 0"
        class="ap-state"
      >
        <Inbox :size="24" :stroke-width="1.5" />
        <span>默认素材库暂无素材</span>
      </div>

      <div v-else class="ap-grid">
        <button
          v-for="a in assetsQ.data.value.items"
          :key="a.id"
          type="button"
          class="ap-item"
          :class="{ 'is-selected': selectedId === a.id }"
          @click="onSelect(a)"
        >
          <div class="ap-thumb">
            <img
              v-if="a.thumbnailUrl"
              :src="a.thumbnailUrl"
              :alt="a.title"
              class="ap-thumb-img"
              draggable="false"
            />
            <div v-else class="ap-thumb-placeholder">
              <Film :size="20" :stroke-width="1.5" />
            </div>
            <span v-if="durationText(a.duration)" class="ap-duration">
              {{ durationText(a.duration) }}
            </span>
            <div v-if="selectedId === a.id" class="ap-check">
              <Check :size="14" :stroke-width="2" />
            </div>
          </div>
          <div class="ap-item-title" :title="a.title">{{ a.title }}</div>
        </button>
      </div>
    </div>

    <template #footer>
      <div class="ap-foot">
        <div class="ap-foot-info">
          <template v-if="selectedAsset">
            已选:<strong>{{ selectedAsset.title }}</strong>
          </template>
          <template v-else>请点击选择一个素材</template>
        </div>
        <div class="ap-foot-actions">
          <button type="button" class="ap-btn" @click="onCancel">取消</button>
          <button
            type="button"
            class="ap-btn ap-btn-primary"
            :disabled="!selectedAsset"
            @click="onConfirm"
          >
            插入
          </button>
        </div>
      </div>
    </template>
  </AppDialog>
</template>

<style scoped>
.ap {
  min-height: 320px;
  max-height: 60vh;
  overflow-y: auto;
}

.ap-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  padding: var(--s-12) 0;
  color: var(--c-text-3);
  font-size: var(--fs-13);
}

.ap-spin {
  animation: ap-spin 1s linear infinite;
}

@keyframes ap-spin {
  to { transform: rotate(360deg); }
}

.ap-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(140px, 1fr));
  gap: var(--s-3);
  padding: var(--s-1);
}

.ap-item {
  appearance: none;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  padding: var(--s-2);
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  cursor: pointer;
  transition: all var(--dur-fast);
  text-align: left;
}

.ap-item:hover {
  border-color: var(--c-primary);
  box-shadow: var(--sh-1);
  transform: translateY(-1px);
}

.ap-item:focus-visible {
  outline: none;
  border-color: var(--c-primary);
  box-shadow: var(--sh-focus);
}

.ap-item.is-selected {
  border-color: var(--c-primary);
  box-shadow: var(--sh-focus);
}

.ap-thumb {
  position: relative;
  aspect-ratio: 16 / 9;
  width: 100%;
  border-radius: var(--r-sm);
  overflow: hidden;
  background: var(--c-surface-2);
}

.ap-thumb-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.ap-thumb-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--c-text-3);
}

.ap-duration {
  position: absolute;
  right: var(--s-1);
  bottom: var(--s-1);
  padding: 0 var(--s-1);
  background: var(--c-overlay-strong);
  color: var(--c-surface);
  border-radius: var(--r-sm);
  font-size: var(--fs-11);
  font-variant-numeric: tabular-nums;
  line-height: 1.5;
}

.ap-check {
  position: absolute;
  right: var(--s-1);
  top: var(--s-1);
  width: 20px;
  height: 20px;
  border-radius: 999px;
  background: var(--c-primary);
  color: var(--c-surface);
  display: flex;
  align-items: center;
  justify-content: center;
}

.ap-item-title {
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ap-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-4);
  width: 100%;
}

.ap-foot-info {
  font-size: var(--fs-12);
  color: var(--c-text-2);
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ap-foot-info strong {
  color: var(--c-text);
  font-weight: 600;
}

.ap-foot-actions {
  display: flex;
  gap: var(--s-2);
  flex-shrink: 0;
}

.ap-btn {
  appearance: none;
  padding: var(--s-2) var(--s-4);
  border-radius: var(--r-md);
  font-size: var(--fs-13);
  font-weight: 500;
  background: var(--c-surface);
  color: var(--c-text);
  border: 1px solid var(--c-border-2);
  cursor: pointer;
  transition: all var(--dur-fast);
}

.ap-btn:hover {
  background: var(--c-surface-2);
  border-color: var(--c-text-3);
}

.ap-btn-primary {
  background: var(--c-primary);
  color: var(--c-surface);
  border-color: var(--c-primary);
}

.ap-btn-primary:hover:not(:disabled) {
  background: var(--c-primary-hover);
  border-color: var(--c-primary-hover);
  box-shadow: var(--sh-primary-glow);
  transform: translateY(-1px);
}

.ap-btn-primary:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
</style>
