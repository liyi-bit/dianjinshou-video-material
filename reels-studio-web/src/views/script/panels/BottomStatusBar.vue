<script setup lang="ts">
/**
 * BottomStatusBar · 32px 底部状态条 · S2
 *
 * "创作者该感觉到视频在呼吸"— 每改一个分镜,总时长 / 进度条 / 字数
 * 实时跳动。目标时长未设时进度条淡出,改为"未设目标"占位。
 */
import { computed } from 'vue'
import type { ShotOutlineItem } from '../editor/shotConverter'

const props = defineProps<{
  items: ShotOutlineItem[]
  /** 已保存字数(来自 scriptData.wordCount,后端统计) */
  savedWordCount: number
  /** 目标时长(秒),null 表示创作者尚未设目标 */
  targetDuration?: number | null
  /** 保存状态文字(复用 useScriptAutoSave.saveStatusText) */
  saveStatusText?: string
}>()

const totalDuration = computed(() =>
  props.items.reduce((sum, it) => sum + (it.duration ?? 0), 0),
)

const hasTarget = computed(() => props.targetDuration != null && props.targetDuration > 0)

const progressPct = computed(() => {
  if (!hasTarget.value) return 0
  const pct = (totalDuration.value / (props.targetDuration ?? 1)) * 100
  return Math.min(100, Math.round(pct))
})

const overTarget = computed(
  () => hasTarget.value && totalDuration.value > (props.targetDuration ?? 0),
)

function fmt(sec: number): string {
  if (sec < 60) return `${sec}s`
  const m = Math.floor(sec / 60)
  const s = sec % 60
  return s === 0 ? `${m}m` : `${m}m${s}s`
}
</script>

<template>
  <footer class="bsb">
    <!-- 总时长 -->
    <div class="bsb-metric">
      <span class="bsb-metric-label">总时长</span>
      <span class="bsb-metric-value" :class="{ 'bsb-metric-value--over': overTarget }">
        {{ fmt(totalDuration) }}
      </span>
      <span v-if="hasTarget" class="bsb-metric-target">/ {{ fmt(targetDuration!) }}</span>
    </div>

    <!-- 进度条 -->
    <div v-if="hasTarget" class="bsb-progress" :class="{ 'bsb-progress--over': overTarget }">
      <div class="bsb-progress-fill" :style="{ width: `${progressPct}%` }" />
    </div>
    <div v-else class="bsb-progress-placeholder">未设目标时长</div>

    <!-- 字数 -->
    <div class="bsb-metric">
      <span class="bsb-metric-label">字数</span>
      <span class="bsb-metric-value">{{ savedWordCount }}</span>
    </div>

    <!-- 分镜数 -->
    <div class="bsb-metric">
      <span class="bsb-metric-label">分镜</span>
      <span class="bsb-metric-value">{{ items.length }}</span>
    </div>

    <!-- 保存状态 -->
    <div v-if="saveStatusText" class="bsb-save">{{ saveStatusText }}</div>
  </footer>
</template>

<style scoped>
.bsb {
  height: 32px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: var(--s-4);
  padding: 0 var(--s-4);
  background: var(--c-surface);
  border-top: 1px solid var(--c-border);
  font-size: var(--fs-11);
  color: var(--c-text-3);
}

.bsb-metric {
  display: inline-flex;
  align-items: baseline;
  gap: 4px;
  flex-shrink: 0;
}

.bsb-metric-label {
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.04em;
  font-size: var(--fs-10);
  font-weight: 600;
}

.bsb-metric-value {
  color: var(--c-text);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  font-size: var(--fs-12);
}

.bsb-metric-value--over {
  color: var(--c-warning);
}

.bsb-metric-target {
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
}

/* 进度条 · 撑满中间 flex 空间 */
.bsb-progress {
  flex: 1;
  min-width: 120px;
  max-width: 420px;
  height: 6px;
  background: rgba(0, 0, 0, 0.04);
  border-radius: 999px;
  overflow: hidden;
}

.bsb-progress-fill {
  height: 100%;
  background: linear-gradient(to right, var(--c-primary), var(--c-primary));
  border-radius: 999px;
  transition: width var(--dur-default) var(--ease-default);
}

.bsb-progress--over .bsb-progress-fill {
  background: linear-gradient(to right, var(--c-warning), var(--c-danger));
}

.bsb-progress-placeholder {
  flex: 1;
  min-width: 120px;
  max-width: 420px;
  text-align: center;
  color: var(--c-text-3);
  font-style: italic;
}

.bsb-save {
  margin-left: auto;
  flex-shrink: 0;
  color: var(--c-text-3);
}
</style>
