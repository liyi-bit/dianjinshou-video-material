<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Film, Check, Brain, Clock3, AlertTriangle, Eye, Sparkles } from 'lucide-vue-next'
import type { AssetListItemDTO } from '@/types/asset'
import { formatDuration } from '@/utils/format'

const props = defineProps<{
  asset: AssetListItemDTO
  selected: boolean
  variant?: 'grid' | 'waterfall'
}>()

defineEmits<{
  (e: 'toggle-select', id: number): void
  (e: 'select', id: number): void
  (e: 'open-detail', id: number): void
  (e: 'contextmenu', id: number, event: MouseEvent): void
  (e: 'drag-start', id: number, event: DragEvent): void
}>()

// AI 解析 5 态 → 原型右上角徽章
type BadgeKind = 'none' | 'queued' | 'parsing' | 'done' | 'failed'

const badge = computed<{ kind: BadgeKind; label: string }>(() => {
  switch (props.asset.analysisStatus) {
    // 排队也视为"解析中",避免用户感觉卡在排队态不动
    case 'pending':
    case 'analyzing':
    case 'running':   return { kind: 'parsing', label: '解析中' }
    case 'done':      return { kind: 'done',    label: '已解析' }
    case 'failed':    return { kind: 'failed',  label: '失败' }
    case 'not_parsed':
    default:          return { kind: 'none',    label: '' }
  }
})

const resolution = computed(() => props.asset.resolution ?? '')
const rating = computed(() => props.asset.rating?.toFixed(1) ?? '—')

// 封面加载失败 → 回退到占位背景
const imgBroken = ref(false)
watch(() => props.asset.thumbnailUrl, () => { imgBroken.value = false })

const hasCover = computed(() => !!props.asset.thumbnailUrl && !imgBroken.value)

// 基于 id 的确定性配色，保证同一张卡片颜色稳定但彼此不同
const placeholderIndex = computed(() => {
  const id = Number(props.asset.id) || 0
  return ((id % 6) + 6) % 6
})
</script>

<template>
  <div
    class="ac"
    :class="{ 'ac-selected': props.selected }"
    draggable="true"
    @click="$emit('select', props.asset.id)"
    @dblclick="$emit('open-detail', props.asset.id)"
    @contextmenu.prevent="$emit('contextmenu', props.asset.id, $event)"
    @dragstart="$emit('drag-start', props.asset.id, $event)"
  >
    <div class="ac-thumb" :class="{ 'ac-thumb-aspect': props.variant !== 'waterfall' }">
      <img
        v-if="hasCover"
        :src="props.asset.thumbnailUrl!"
        :alt="props.asset.title"
        class="ac-img"
        loading="lazy"
        @error="imgBroken = true"
      />
      <div v-else class="ac-thumb-empty" :class="`ac-thumb-empty-${placeholderIndex}`">
        <Film :size="32" :stroke-width="1.25" class="ac-thumb-empty-icon" />
      </div>

      <!-- 左上:圆形勾选 -->
      <button
        type="button"
        class="ac-check"
        :class="{ 'ac-check-on': props.selected }"
        @click.stop="$emit('toggle-select', props.asset.id)"
      >
        <Check v-if="props.selected" :size="12" :stroke-width="2.5" />
      </button>

      <!-- 左上(勾选右边):AI 解析徽章 -->
      <div
        v-if="badge.kind !== 'none'"
        class="ai-badge"
        :class="`ai-badge-${badge.kind}`"
      >
        <Clock3         v-if="badge.kind === 'queued'"  :size="10" :stroke-width="2" />
        <Sparkles       v-else-if="badge.kind === 'parsing'" :size="10" :stroke-width="2" />
        <Brain          v-else-if="badge.kind === 'done'"    :size="10" :stroke-width="2" />
        <AlertTriangle  v-else-if="badge.kind === 'failed'"  :size="10" :stroke-width="2" />
        <span>{{ badge.label }}</span>
      </div>

      <!-- 右下:时长 -->
      <span class="ac-duration">{{ formatDuration(props.asset.duration ?? 0) }}</span>

      <!-- 悬浮:底部渐变操作条 -->
      <div class="ac-hover-bar">
        <button
          type="button"
          class="ac-hover-btn"
          @click.stop="$emit('open-detail', props.asset.id)"
        >
          <Eye :size="12" :stroke-width="1.5" />
          详情
        </button>
      </div>
    </div>

    <div class="ac-body">
      <div class="ac-title">{{ props.asset.title }}</div>
      <div class="ac-meta">
        <span class="ac-rating">⭐ {{ rating }}</span>
        <span v-if="resolution" class="ac-sep">·</span>
        <span v-if="resolution">{{ resolution }}</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.ac {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  overflow: hidden;
  cursor: pointer;
  transition: transform var(--dur-default) var(--ease-default),
              box-shadow var(--dur-default) var(--ease-default),
              border-color var(--dur-fast);
  position: relative;
}

.ac:hover {
  transform: translateY(-1px);
  box-shadow: var(--sh-3);
  border-color: var(--c-border-2);
}

.ac-selected,
.ac-selected:hover {
  border-color: var(--c-primary);
  box-shadow: 0 0 0 2px var(--c-primary-bg), var(--sh-3);
}

.ac-thumb {
  position: relative;
  background: var(--c-surface-2);
  overflow: hidden;
}

.ac-thumb-aspect {
  /* 原 9/16 竖屏，高度缩至 80%：9 / (16 × 0.8) = 9 / 12.8 */
  aspect-ratio: 9 / 12.8;
}

.ac-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  /* 瀑布流：图片无固定比例，最短不低于 160px（比最矮横屏视频略高） */
  min-height: 160px;
}

.ac-thumb-empty {
  width: 100%;
  height: 100%;
  /* 网格模式由 aspect-ratio 撑高，这里给瀑布流占位卡兜底最低高度 */
  min-height: 160px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: rgba(255, 255, 255, 0.92);
  position: relative;
  overflow: hidden;
}

.ac-thumb-empty::after {
  content: '';
  position: absolute;
  inset: 0;
  background:
    radial-gradient(120% 80% at 50% 0%, rgba(255, 255, 255, 0.22), transparent 55%),
    radial-gradient(90% 60% at 100% 100%, rgba(0, 0, 0, 0.18), transparent 60%);
  pointer-events: none;
}

.ac-thumb-empty-icon {
  position: relative;
  z-index: 1;
  filter: drop-shadow(0 1px 2px rgba(0, 0, 0, 0.18));
}

/* 6 套字母兜底封面:香槟金主 + 保留多样性辅色 */
.ac-thumb-empty-0 { background: linear-gradient(135deg, #D4AF37 0%, #E6C558 100%); }
.ac-thumb-empty-1 { background: linear-gradient(135deg, #8B5CF6 0%, #E11D74 100%); }
.ac-thumb-empty-2 { background: linear-gradient(135deg, #E89200 0%, #E11D74 100%); }
.ac-thumb-empty-3 { background: linear-gradient(135deg, #A8862B 0%, #D4AF37 100%); }
.ac-thumb-empty-4 { background: linear-gradient(135deg, #5856D6 0%, #8B5CF6 100%); }
.ac-thumb-empty-5 { background: linear-gradient(135deg, #1A1611 0%, #5856D6 100%); }

/* ---------- 左上:圆形勾选 ---------- */
.ac-check {
  position: absolute;
  top: 6px;
  left: 6px;
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.95);
  border: 1.5px solid var(--c-border-2);
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--c-text-3);
  cursor: pointer;
  z-index: 2;
  padding: 0;
  transition: all var(--dur-fast);
}

.ac-check:hover {
  border-color: var(--c-primary);
}

.ac-check-on {
  background: var(--c-primary);
  border-color: var(--c-primary);
  color: #fff;
}

/* ---------- AI 徽章(紧挨勾选右边) ---------- */
.ai-badge {
  position: absolute;
  top: 6px;
  left: 32px;
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 2px 6px;
  border-radius: 10px;
  font-size: 9px;
  font-weight: 700;
  letter-spacing: 0.3px;
  z-index: 2;
}

.ai-badge-queued {
  background: var(--c-border);
  color: var(--c-text-2);
}

.ai-badge-parsing {
  background: linear-gradient(90deg, var(--c-purple), #5856D6);
  color: #fff;
  animation: ai-pulse 1.5s infinite;
}

.ai-badge-done {
  background: #F0E6FF;
  color: var(--c-purple);
  border: 1px solid #D4B8F0;
}

.ai-badge-failed {
  background: rgba(217, 59, 48, 0.1);
  color: var(--c-danger);
  border: 1px solid rgba(217, 59, 48, 0.35);
}

@keyframes ai-pulse {
  0%, 100% { opacity: 1; }
  50%      { opacity: 0.75; }
}

/* ---------- 悬浮:底部渐变操作条 ---------- */
.ac-hover-bar {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  padding: var(--s-8) var(--s-2) var(--s-2);
  background: linear-gradient(to top, rgba(0, 0, 0, 0.5), transparent);
  display: flex;
  align-items: center;
  gap: var(--s-1);
  opacity: 0;
  transform: translateY(4px);
  transition: opacity var(--dur-fast), transform var(--dur-fast);
  z-index: 3;
  pointer-events: none;
}

.ac:hover .ac-hover-bar {
  opacity: 1;
  transform: translateY(0);
  pointer-events: auto;
}

.ac-hover-btn {
  flex: 1;
  min-width: 0;
  max-width: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 3px;
  padding: 3px var(--s-2);
  background: rgba(255, 255, 255, 0.9);
  backdrop-filter: blur(4px);
  color: var(--c-text);
  border: none;
  border-radius: var(--r-sm);
  font-size: var(--fs-11);
  font-weight: 500;
  font-family: inherit;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  cursor: pointer;
  transition: all var(--dur-fast);
}

.ac-hover-btn:hover {
  background: var(--c-surface);
  color: var(--c-primary);
}

/* ---------- 右下:时长 ---------- */
.ac-duration {
  position: absolute;
  bottom: 6px;
  right: 6px;
  background: rgba(0, 0, 0, 0.6);
  color: #fff;
  font-size: var(--fs-11);
  font-weight: 500;
  padding: 1px 6px;
  border-radius: 3px;
  font-variant-numeric: tabular-nums;
  z-index: 2;
}

/* ---------- 卡片信息区 ---------- */
.ac-body {
  padding: 9px 11px 11px;
}

.ac-title {
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-text);
  line-height: 1.4;
  letter-spacing: -0.01em;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  margin-bottom: 5px;
}

.ac-meta {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
}

.ac-rating {
  color: var(--c-warning);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.ac-sep {
  color: var(--c-text-3);
}
</style>
