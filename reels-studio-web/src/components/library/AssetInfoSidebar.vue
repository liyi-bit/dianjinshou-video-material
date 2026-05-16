<script setup lang="ts">
import { computed, ref, onMounted, onUnmounted, watch, nextTick } from 'vue'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import {
  Film, Star, FolderClosed, Hash, Link2, ExternalLink,
  Plus, Eye, Heart, MessageCircle, Share2, Bookmark,
} from 'lucide-vue-next'
import type { AssetListItemDTO, AssetDetailDTO } from '@/types/asset'
import { getAssetDetail } from '@/api/asset'
import { updateAssetTags } from '@/api/tag'
import { formatDuration, formatFileSize } from '@/utils/format'
import TagPicker from './TagPicker.vue'

const props = defineProps<{
  asset: AssetListItemDTO | null
  folderName: string | null
  libraryName: string
  totalAssets: number
  totalSize: string | null
}>()

// 选中素材时拉取完整详情（folders/notes/updatedAt 等）
const detailQ = useQuery({
  queryKey: ['sidebar-asset-detail', computed(() => props.asset?.id ?? null)] as const,
  enabled: computed(() => props.asset != null),
  queryFn: async () => {
    const res = await getAssetDetail(props.asset!.id)
    return res.data.data
  },
  staleTime: 30_000,
})

const detail = computed<AssetDetailDTO | null>(() => detailQ.data.value ?? null)

function formatDateTime(v: string | null | undefined): string {
  if (!v) return ''
  const d = new Date(v)
  return Number.isNaN(d.getTime()) ? v : d.toLocaleString('zh-CN', { hour12: false })
}

const createdAtStr = computed(() => formatDateTime(props.asset?.createdAt))
const publishedAtStr = computed(() => formatDateTime(detail.value?.publishedAt))

const ratingFilled = computed(() => {
  const r = props.asset?.rating ?? 0
  return Array.from({ length: 5 }, (_, i) => i < Math.round(r))
})

const sourceLabel = computed(() => {
  switch (props.asset?.sourceType) {
    case 'upload':    return '本地上传'
    case 'plugin':    return '浏览器插件'
    case 'url':       return 'URL 导入'
    case 'watch_dir': return '监听目录'
    default:          return '—'
  }
})

// ── 社交指标 ──
function formatMetric(n: number | null | undefined): string {
  if (n == null) return '—'
  if (n === 0) return '0'
  if (n >= 100_000_000) return (n / 100_000_000).toFixed(1) + '亿'
  if (n >= 10_000) return (n / 10_000).toFixed(1) + 'w'
  if (n >= 1000) return (n / 1000).toFixed(1) + 'k'
  return String(n)
}

const metrics = computed(() => {
  const a = detail.value
  return [
    { key: 'play',     label: '播放', icon: Eye,           value: formatMetric(a?.playCount),     raw: a?.playCount },
    { key: 'like',     label: '点赞', icon: Heart,         value: formatMetric(a?.likeCount),     raw: a?.likeCount },
    { key: 'comment',  label: '评论', icon: MessageCircle, value: formatMetric(a?.commentCount),  raw: a?.commentCount },
    { key: 'share',    label: '分享', icon: Share2,        value: formatMetric(a?.shareCount),    raw: a?.shareCount },
    { key: 'bookmark', label: '收藏', icon: Bookmark,      value: formatMetric(a?.bookmarkCount), raw: a?.bookmarkCount },
  ]
})

const hasAnyMetric = computed(() =>
  metrics.value.some((m) => m.raw != null && m.raw > 0),
)

// ── 封面方向：竖屏素材走 9:16 预览 ──
const isPortrait = computed(() => {
  const w = detail.value?.width
  const h = detail.value?.height
  if (w && h) return h > w
  // 详情未到位时用 resolution 字符串兜底 (如 "1080x1920")
  const res = props.asset?.resolution
  if (res) {
    const m = /^(\d+)\s*[x×]\s*(\d+)$/i.exec(res.trim())
    if (m) return Number(m[2]) > Number(m[1])
  }
  return false
})

// ── 标签编辑 ──
const tagPickerOpen = ref(false)
const queryClient = useQueryClient()
const optimisticTags = ref<string[] | null>(null)
const tagBtnRef = ref<HTMLButtonElement | null>(null)

// 浮层位置（fixed 坐标）
const pickerPos = ref({ top: 0, left: 0, width: 0 })

function computePickerPos() {
  const btn = tagBtnRef.value
  if (!btn) return
  const r = btn.getBoundingClientRect()
  pickerPos.value = {
    top: r.bottom + 6,
    left: r.left,
    width: Math.max(r.width, 220),
  }
}

async function openTagPicker() {
  tagPickerOpen.value = true
  await nextTick()
  computePickerPos()
}

function closeTagPicker() {
  tagPickerOpen.value = false
}

function onBackdropClick() {
  closeTagPicker()
}

// 窗口滚动/resize 时重新计算位置
function onScrollOrResize() {
  if (tagPickerOpen.value) computePickerPos()
}

onMounted(() => {
  window.addEventListener('scroll', onScrollOrResize, true)
  window.addEventListener('resize', onScrollOrResize)
})

onUnmounted(() => {
  window.removeEventListener('scroll', onScrollOrResize, true)
  window.removeEventListener('resize', onScrollOrResize)
})

// 切换素材时关闭 picker
watch(() => props.asset?.id, () => { closeTagPicker() })

const currentTags = computed(() => optimisticTags.value ?? props.asset?.tags ?? [])

async function onTagsChange(newTags: string[]) {
  if (!props.asset) return
  optimisticTags.value = newTags
  try {
    await updateAssetTags(props.asset.id, newTags)
    queryClient.invalidateQueries({ queryKey: ['assets'] })
    queryClient.invalidateQueries({ queryKey: ['filter-counts'] })
    queryClient.invalidateQueries({ queryKey: ['sidebar-asset-detail'] })
    optimisticTags.value = null
  } catch {
    optimisticTags.value = null
    detailQ.refetch()
  }
}

function openSourceUrl() {
  if (props.asset?.sourceUrl) {
    window.open(props.asset.sourceUrl, '_blank', 'noopener,noreferrer')
  }
}
</script>

<template>
  <aside class="ais">
    <!-- 状态 A：未选中素材 → 文件夹/筛选信息 -->
    <template v-if="!asset">
      <div class="ais-folder-head">{{ folderName ?? libraryName }}</div>
      <div class="ais-folder-section">
        <div class="ais-folder-label">基本信息</div>
        <dl class="ais-folder-dl">
          <dt>文件数</dt>
          <dd>{{ totalAssets }}</dd>
          <template v-if="totalSize">
            <dt>总大小</dt>
            <dd>{{ totalSize }}</dd>
          </template>
        </dl>
      </div>
    </template>

    <!-- 状态 B：选中素材 → 基本信息 -->
    <template v-else>
      <!-- 封面缩略图 -->
      <div class="ais-thumb" :class="{ 'ais-thumb-portrait': isPortrait }">
        <img
          v-if="asset.thumbnailUrl"
          :src="asset.thumbnailUrl"
          :alt="asset.title"
          class="ais-thumb-img"
          loading="lazy"
        />
        <div v-else class="ais-thumb-empty">
          <Film :size="32" :stroke-width="1.5" />
        </div>
      </div>

      <!-- 标题 + 描述 -->
      <div class="ais-title">{{ asset.title }}</div>
      <div v-if="asset.description" class="ais-desc">{{ asset.description }}</div>

      <!-- 评分 -->
      <div class="ais-rating-row">
        <span class="ais-rating-label">评分</span>
        <span class="ais-rating">
          <Star
            v-for="(filled, i) in ratingFilled"
            :key="i"
            :size="13"
            :stroke-width="1.5"
            :class="filled ? 'ais-star-on' : 'ais-star-off'"
          />
        </span>
      </div>

      <!-- 标签 -->
      <section class="ais-section">
        <div class="ais-label">标签</div>
        <div v-if="asset.tags.length > 0" class="ais-tag-list">
          <span v-for="tag in asset.tags" :key="tag" class="ais-tag">
            <Hash :size="9" :stroke-width="1.5" />
            {{ tag }}
          </span>
        </div>
        <div class="ais-tag-edit-wrap">
          <button
            ref="tagBtnRef"
            type="button"
            class="ais-add-btn"
            @click="tagPickerOpen ? closeTagPicker() : openTagPicker()"
          >
            <Plus :size="12" :stroke-width="1.5" />
            {{ asset.tags.length > 0 ? '编辑标签' : '添加标签' }}
          </button>

          <!-- Teleport 到 body 以脱离侧栏 overflow 裁剪 -->
          <Teleport to="body">
            <template v-if="tagPickerOpen">
              <!-- 透明遮罩，点击关闭 -->
              <div class="ais-picker-backdrop" @click="onBackdropClick" />
              <div
                class="ais-picker-portal"
                :style="{
                  top: pickerPos.top + 'px',
                  left: pickerPos.left + 'px',
                  width: pickerPos.width + 'px',
                }"
              >
                <TagPicker
                  :model-value="currentTags"
                  @update:model-value="onTagsChange"
                />
              </div>
            </template>
          </Teleport>
        </div>
      </section>

      <!-- 备注 -->
      <section v-if="detail?.notes" class="ais-section">
        <div class="ais-label">备注</div>
        <div class="ais-note">
          <Link2 :size="12" :stroke-width="1.5" />
          {{ detail.notes }}
        </div>
      </section>

      <!-- 文件信息 -->
      <section class="ais-section ais-section-bordered">
        <div class="ais-label">文件信息</div>
        <dl class="ais-info">
          <dt>素材 ID</dt>
          <dd class="ais-mono">{{ asset.assetId }}</dd>

          <dt>分辨率</dt>
          <dd>
            {{ asset.resolution || '—' }}
            <span
              v-if="detail?.width && detail?.height"
              class="ais-info-sub"
            >({{ detail.width }}×{{ detail.height }})</span>
          </dd>

          <dt>时长</dt>
          <dd>{{ asset.duration ? formatDuration(asset.duration) : '—' }}</dd>

          <dt>大小</dt>
          <dd>{{ asset.fileSize ? formatFileSize(asset.fileSize) : '—' }}</dd>

          <dt>格式</dt>
          <dd>{{ asset.format || '—' }}</dd>

          <dt>来源</dt>
          <dd class="ais-info-inline">
            {{ sourceLabel }}
            <button
              v-if="asset.sourceUrl"
              type="button"
              class="ais-info-link"
              title="打开原始链接"
              @click="openSourceUrl"
            >
              <ExternalLink :size="11" :stroke-width="1.75" />
            </button>
          </dd>

          <template v-if="detail?.authorName">
            <dt>作者</dt>
            <dd>{{ detail.authorName }}</dd>
          </template>

          <template v-if="publishedAtStr">
            <dt>发布</dt>
            <dd>{{ publishedAtStr }}</dd>
          </template>

          <template v-if="detail && detail.folders.length > 0">
            <dt>文件夹</dt>
            <dd class="ais-info-folders">
              <span v-for="f in detail.folders" :key="f.id" class="ais-tag ais-tag-folder">
                <FolderClosed :size="9" :stroke-width="1.5" />
                {{ f.name }}
              </span>
            </dd>
          </template>

          <dt>下载次数</dt>
          <dd>{{ (asset.downloadCount ?? 0) }} 次</dd>

          <dt>上传者</dt>
          <dd>{{ asset.createdBy.name }}</dd>

          <dt>创建时间</dt>
          <dd>{{ createdAtStr }}</dd>
        </dl>
      </section>

      <!-- 原始 URL(完整可点) -->
      <section v-if="asset.sourceUrl" class="ais-section">
        <button type="button" class="ais-url" @click="openSourceUrl">
          <Link2 :size="12" :stroke-width="1.5" />
          <span class="ais-url-text">{{ asset.sourceUrl }}</span>
          <ExternalLink :size="10" :stroke-width="1.5" class="ais-url-ext" />
        </button>
      </section>

      <!-- 社交指标 -->
      <section v-if="hasAnyMetric" class="ais-section ais-section-bordered">
        <div class="ais-label">社交指标</div>
        <div class="ais-metrics">
          <div
            v-for="m in metrics"
            :key="m.key"
            class="ais-metric"
            :class="{ 'is-zero': m.raw == null || m.raw === 0 }"
          >
            <component :is="m.icon" :size="12" :stroke-width="1.75" class="ais-metric-icon" />
            <div class="ais-metric-body">
              <div class="ais-metric-key">{{ m.label }}</div>
              <div class="ais-metric-val">{{ m.value }}</div>
            </div>
          </div>
        </div>
      </section>

    </template>
  </aside>
</template>

<style scoped>
.ais {
  width: 240px;
  min-width: 0;
  flex-shrink: 0;
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  overflow-y: auto;
  overflow-x: hidden;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 0;
  align-self: stretch;
}

/* ── 状态 A：文件夹信息 ── */
.ais-folder-head {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
  padding: 14px 16px;
  border-bottom: 1px solid var(--c-border-soft, #f0f1f3);
}

.ais-folder-section {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  padding: 13px 16px;
}

.ais-folder-label {
  font-size: var(--fs-11);
  font-weight: 500;
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.04em;
}

.ais-folder-dl {
  display: grid;
  grid-template-columns: 60px 1fr;
  gap: var(--s-1) var(--s-2);
  font-size: var(--fs-13);
  margin: 0;
}

.ais-folder-dl dt {
  color: var(--c-text-3);
}

.ais-folder-dl dd {
  color: var(--c-text);
  margin: 0;
  font-weight: 600;
}

/* ── 状态 B：素材信息 ── */
.ais-thumb {
  width: calc(100% - 32px);
  aspect-ratio: 16 / 10;
  margin: 16px 16px 0;
  background: var(--c-surface-2);
  border-radius: var(--r-md);
  overflow: hidden;
  border: 1px solid var(--c-border);
  /* 长内容时阻止 flex column 挤压缩略图 */
  flex-shrink: 0;
}

/* 竖屏素材：按 9:16 预览，宽度居中收窄以贴合真实比例 */
.ais-thumb-portrait {
  aspect-ratio: 9 / 16;
  width: 60%;
  max-width: 140px;
  margin-left: auto;
  margin-right: auto;
}

.ais-thumb-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.ais-thumb-empty {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--c-text-3);
}

.ais-title {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
  line-height: 1.4;
  padding: 12px 16px 0;
  /* 长 ID / 无空格英文串也能在任意字符处换行,不再把侧栏撑爆 */
  overflow-wrap: anywhere;
  word-break: break-word;
  min-width: 0;
}

.ais-desc {
  font-size: var(--fs-12);
  color: var(--c-text-2);
  line-height: 1.5;
  padding: 4px 16px 0;
  overflow-wrap: anywhere;
  word-break: break-word;
  min-width: 0;
}

.ais-rating-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  border-bottom: 1px solid var(--c-border-soft, #f0f1f3);
  margin-top: 12px;
}

.ais-rating-label {
  font-size: var(--fs-12);
  color: var(--c-text-3);
}

.ais-rating {
  display: inline-flex;
  align-items: center;
  gap: 2px;
}

.ais-star-on {
  color: var(--c-warning);
  fill: currentColor;
}

.ais-star-off {
  color: var(--c-border-2);
}

.ais-section {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  padding: 13px 16px;
  border-bottom: 1px solid var(--c-border-soft, #f0f1f3);
}

.ais-section:last-child {
  border-bottom: none;
}

.ais-section-bordered {
  /* 兼容既有 class, 样式与 .ais-section 相同 */
}

.ais-label {
  font-size: 10px;
  font-weight: 600;
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.09em;
  margin-bottom: 4px;
}

.ais-note {
  display: flex;
  align-items: flex-start;
  gap: var(--s-1);
  font-size: var(--fs-12);
  color: var(--c-text);
  line-height: 1.5;
}

.ais-url {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-1) var(--s-2);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  color: var(--c-primary);
  font-size: var(--fs-11);
  font-family: inherit;
  cursor: pointer;
  transition: all var(--dur-fast);
  min-width: 0;
}

.ais-url:hover {
  border-color: var(--c-primary);
  background: var(--c-primary-bg);
}

.ais-url-text {
  flex: 1;
  min-width: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ais-url-ext {
  flex-shrink: 0;
  color: var(--c-text-3);
}

.ais-tag-list {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  min-width: 0;
  max-width: 100%;
}

.ais-tag {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 2px var(--s-2);
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-size: var(--fs-11);
  font-weight: 500;
  border-radius: var(--r-sm);
  max-width: 100%;
  min-width: 0;
  overflow-wrap: anywhere;
  word-break: break-word;
}

.ais-tag > :global(svg) {
  flex-shrink: 0;
}

.ais-tag-folder {
  background: var(--c-overlay-soft);
  color: var(--c-text-2);
}

.ais-add-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: var(--s-1) var(--s-2);
  border: 1px dashed var(--c-border-2);
  border-radius: var(--r-sm);
  background: transparent;
  color: var(--c-text-3);
  font-size: var(--fs-11);
  font-family: inherit;
  cursor: pointer;
  transition: all var(--dur-fast);
  align-self: flex-start;
}

.ais-add-btn:hover:not(:disabled) {
  border-color: var(--c-primary);
  color: var(--c-primary);
}

.ais-add-btn:disabled {
  cursor: not-allowed;
}

.ais-tag-edit-wrap {
  position: relative;
}

/* portal 层：渲染到 body，脱离侧栏 overflow 裁剪 */


/* 文件信息 dl */
.ais-info {
  display: grid;
  grid-template-columns: 64px 1fr;
  gap: var(--s-2) var(--s-3);
  font-size: var(--fs-12);
  margin: 0;
}

.ais-info dt {
  color: var(--c-text-3);
  font-weight: 400;
  line-height: 1.5;
}

.ais-info dd {
  color: var(--c-text);
  margin: 0;
  min-width: 0;
  word-break: break-all;
  font-weight: 500;
  line-height: 1.5;
}

.ais-mono {
  font-family: var(--font-mono);
  font-size: var(--fs-11);
  color: var(--c-text-2) !important;
}

.ais-info-sub {
  color: var(--c-text-3);
  font-weight: 400;
  margin-left: 2px;
}

.ais-info-inline {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
}

.ais-info-link {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  background: transparent;
  border: none;
  color: var(--c-primary);
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: background var(--dur-fast);
}

.ais-info-link:hover {
  background: var(--c-primary-bg);
}

.ais-info-folders {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  min-width: 0;
  max-width: 100%;
}

/* 社交指标 */
.ais-metrics {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--s-2);
}

.ais-metric {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-2);
  background: var(--c-surface-2);
  border-radius: var(--r-sm);
  border: 1px solid var(--c-border);
}

.ais-metric.is-zero {
  opacity: 0.55;
}

.ais-metric-icon {
  color: var(--c-text-3);
  flex-shrink: 0;
}

.ais-metric-body {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.ais-metric-key {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  line-height: 1.2;
}

.ais-metric-val {
  font-size: var(--fs-14);
  font-weight: 700;
  color: var(--c-text);
  font-variant-numeric: tabular-nums;
  line-height: 1.2;
}
</style>

<style>
/* portal 层：渲染到 body，fixed 定位，不受任何 overflow 裁剪 */
.ais-picker-backdrop {
  position: fixed;
  inset: 0;
  z-index: 1999;
}

.ais-picker-portal {
  position: fixed;
  z-index: 2000;
  min-width: 220px;
}

/* 让 TagPicker 撑满 portal 宽度 */
.ais-picker-portal .tp {
  width: 100%;
  max-width: 100%;
}
</style>
