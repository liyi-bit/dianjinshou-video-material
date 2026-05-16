<script setup lang="ts">
/**
 * P05 · 时间轴
 *
 * 第二版:
 * - 工具栏:选择 / 选区 / 评论 / AI / 设置(前四项联动父组件)
 * - 选区工具:在轨道上拖拽生成 [startMs, endMs],松手 emit 'selection-end' + 鼠标坐标
 * - AI 按钮:emit 'ai-analyze' 触发父组件的 AI 爆点分析(和侧栏同源)
 * - 评论工具:轨道点击 emit 'comment-anchor'(ms)
 * - 真实数据:hotspots 区间高亮段 + currentSec 播放头 + 选区预览条
 */
import { computed, ref, watch } from 'vue'
import {
  Square,
  MessageSquare,
  Sparkles,
  Loader2,
} from 'lucide-vue-next'
import type { HotspotVo } from '@/api/breakdown'

// null = 默认模式(单击时间轴即 seek);range = 拖拽选区;comment = 点击打评论锚点
export type TimelineTool = 'range' | 'comment' | null

// 拖拽小于该毫秒数视为点击 seek,而非生成一个无意义的极短选区
const CLICK_VS_DRAG_THRESHOLD_MS = 200

const props = defineProps<{
  durationSec: number
  currentSec: number
  hotspots: HotspotVo[]
  tool: TimelineTool
  aiBusy: boolean
}>()

const emit = defineEmits<{
  (e: 'seek', ms: number): void
  (e: 'update:tool', t: TimelineTool): void
  (e: 'ai-analyze'): void
  (e: 'selection-end', payload: { startMs: number; endMs: number; clientX: number; clientY: number }): void
  (e: 'comment-anchor', ms: number): void
}>()

const totalSec = computed(() => Math.max(props.durationSec, 1))

const ticks = computed(() => {
  const t: { left: string; label: string; major: boolean }[] = []
  const count = 13
  for (let i = 0; i < count; i++) {
    const pct = (i / (count - 1)) * 100
    const sec = (i / (count - 1)) * totalSec.value
    t.push({
      left: `${pct}%`,
      label: `${sec.toFixed(0)}s`,
      major: i % 4 === 0,
    })
  }
  return t
})

const filmstripBlocks = Array.from({ length: 30 }, (_, i) => i)
const waveformBars = Array.from({ length: 60 }, (_, i) => {
  const seed = Math.sin(i * 12.9898) * 43758.5453
  return 25 + Math.abs(seed - Math.floor(seed)) * 70
})

const playheadLeft = computed(() => `${(props.currentSec / totalSec.value) * 100}%`)

const hotspotBands = computed(() =>
  props.hotspots.map((h) => ({
    id: h.hotspotId,
    source: h.source,
    left: `${(h.startMs / 1000 / totalSec.value) * 100}%`,
    width: `${Math.max(0.5, ((h.endMs - h.startMs) / 1000 / totalSec.value) * 100)}%`,
    title: h.title || h.category || '爆点',
    startMs: h.startMs,
  })),
)

// ── 选区拖拽 ──
const dragStartMs = ref<number | null>(null)
const dragEndMs = ref<number | null>(null)
const dragging = ref(false)

const selectionStyle = computed(() => {
  if (dragStartMs.value == null || dragEndMs.value == null) return null
  const lo = Math.min(dragStartMs.value, dragEndMs.value)
  const hi = Math.max(dragStartMs.value, dragEndMs.value)
  return {
    left: `${(lo / 1000 / totalSec.value) * 100}%`,
    width: `${Math.max(0.2, ((hi - lo) / 1000 / totalSec.value) * 100)}%`,
  }
})

function msFromEvent(e: MouseEvent, el: HTMLElement): number {
  const rect = el.getBoundingClientRect()
  const x = Math.max(0, Math.min(rect.width, e.clientX - rect.left))
  const ratio = x / rect.width
  return Math.round(ratio * totalSec.value * 1000)
}

function onTrackMouseDown(e: MouseEvent) {
  const el = e.currentTarget as HTMLElement
  const ms = msFromEvent(e, el)
  if (props.tool === 'range') {
    dragStartMs.value = ms
    dragEndMs.value = ms
    dragging.value = true

    const onMove = (ev: MouseEvent) => {
      if (!dragging.value) return
      dragEndMs.value = msFromEvent(ev, el)
    }
    const onUp = (ev: MouseEvent) => {
      window.removeEventListener('mousemove', onMove)
      window.removeEventListener('mouseup', onUp)
      if (!dragging.value || dragStartMs.value == null || dragEndMs.value == null) return
      dragging.value = false
      const lo = Math.min(dragStartMs.value, dragEndMs.value)
      const hi = Math.max(dragStartMs.value, dragEndMs.value)
      if (hi - lo < CLICK_VS_DRAG_THRESHOLD_MS) {
        dragStartMs.value = null
        dragEndMs.value = null
        emit('seek', lo)
        return
      }
      emit('selection-end', {
        startMs: lo,
        endMs: hi,
        clientX: ev.clientX,
        clientY: ev.clientY,
      })
    }
    window.addEventListener('mousemove', onMove)
    window.addEventListener('mouseup', onUp)
    e.preventDefault()
  } else if (props.tool === 'comment') {
    emit('comment-anchor', ms)
  } else {
    emit('seek', ms)
  }
}

function clearSelection() {
  dragStartMs.value = null
  dragEndMs.value = null
}
defineExpose({ clearSelection })

// ── 缩放 ──
const ZOOM_OPTIONS = [1, 2, 4, 8] as const
type Zoom = (typeof ZOOM_OPTIONS)[number]
const zoom = ref<Zoom>(1)
const scaleStyle = computed(() => ({
  width: `${zoom.value * 100}%`,
  minWidth: '100%',
}))
const scrollRef = ref<HTMLElement | null>(null)

function setZoom(z: Zoom) {
  zoom.value = z
}

// 缩放或播放头变动时,让播放头大致居中在可见区域
watch([zoom, () => props.currentSec], () => {
  const el = scrollRef.value
  if (!el || zoom.value === 1) return
  const innerWidth = el.scrollWidth
  const playheadX = (props.currentSec / totalSec.value) * innerWidth
  const target = playheadX - el.clientWidth / 2
  el.scrollTo({ left: Math.max(0, target), behavior: 'smooth' })
})

function setTool(t: TimelineTool) {
  // 再次点击已激活的工具 → 退出回默认模式
  const next = props.tool === t ? null : t
  emit('update:tool', next)
  if (next !== 'range') clearSelection()
}
</script>

<template>
  <div class="ts-root">
    <!-- 工具栏 -->
    <div class="ts-tools">
      <div class="ts-tool-wrap">
        <button
          type="button"
          class="ts-tool"
          :class="{ 'ts-tool-active': props.tool === 'range' }"
          title="拖动时间线生成选区,再次点击取消"
          @click="setTool('range')"
        >
          <Square :size="14" :stroke-width="1.5" />
          选区
        </button>
        <span v-if="props.tool === 'range'" class="ts-tool-pop">拖动时间线生成选区</span>
      </div>
      <div class="ts-tool-wrap">
        <button
          type="button"
          class="ts-tool"
          :class="{ 'ts-tool-active': props.tool === 'comment' }"
          title="点击时间线创建评论锚点,再次点击取消"
          @click="setTool('comment')"
        >
          <MessageSquare :size="14" :stroke-width="1.5" />
          评论
        </button>
        <span v-if="props.tool === 'comment'" class="ts-tool-pop">点击时间线创建评论锚点</span>
      </div>
      <button
        type="button"
        class="ts-tool ts-tool-ai"
        :disabled="props.aiBusy"
        @click="emit('ai-analyze')"
      >
        <Loader2 v-if="props.aiBusy" :size="14" :stroke-width="1.5" class="ts-spin" />
        <Sparkles v-else :size="14" :stroke-width="1.5" />
        AI
      </button>
      <span class="ts-tool-spacer" />
      <span class="ts-zoom-label">缩放</span>
      <button
        v-for="z in [1, 2, 4, 8] as const"
        :key="z"
        type="button"
        class="ts-tool"
        :class="{ 'ts-tool-active': zoom === z }"
        @click="setZoom(z)"
      >
        {{ z }}×
      </button>
    </div>

    <div ref="scrollRef" class="ts-scroll">
     <div class="ts-scale" :style="scaleStyle">
    <!-- 标尺 -->
    <div class="ts-ruler">
      <span
        v-for="(t, i) in ticks"
        :key="i"
        class="ts-tick"
        :class="{ 'ts-tick-major': t.major }"
        :style="{ left: t.left }"
      >
        {{ t.label }}
      </span>
    </div>

    <!-- filmstrip 行 -->
    <div
      class="ts-track"
      :class="{ 'ts-track-range': props.tool === 'range' }"
      @mousedown="onTrackMouseDown"
    >
      <div class="ts-filmstrip">
        <span
          v-for="i in filmstripBlocks"
          :key="i"
          class="ts-frame"
          :style="{ background: `linear-gradient(135deg, hsl(${(i * 18) % 360} 30% 70%), hsl(${(i * 18 + 40) % 360} 30% 55%))` }"
        />
      </div>
      <!-- 区间高亮(爆点段) -->
      <div
        v-for="band in hotspotBands"
        :key="band.id"
        class="ts-band"
        :class="{ 'ts-band-manual': band.source === 'manual' }"
        :style="{ left: band.left, width: band.width }"
        :title="band.title"
        @mousedown.stop
        @click.stop="emit('seek', band.startMs)"
      >
        <span class="ts-band-label">{{ band.title }}</span>
      </div>
      <!-- 拖拽选区预览 -->
      <div v-if="selectionStyle" class="ts-selection" :style="selectionStyle" />
      <!-- 播放头 -->
      <div class="ts-playhead" :style="{ left: playheadLeft }" />
    </div>

    <!-- 波形 -->
    <div class="ts-wave">
      <span
        v-for="(h, i) in waveformBars"
        :key="i"
        class="ts-wave-bar"
        :style="{ height: `${h}%` }"
      />
      <div class="ts-playhead ts-playhead-mini" :style="{ left: playheadLeft }" />
    </div>
     </div>
    </div>
  </div>
</template>

<style scoped>
.ts-root {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  padding: var(--s-3);
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
}

.ts-tools {
  display: flex;
  align-items: center;
  gap: var(--s-1);
}
.ts-tool {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px var(--s-2);
  border-radius: var(--r-sm);
  border: 1px solid var(--c-border);
  background: var(--c-surface-2);
  color: var(--c-text-2);
  font-size: var(--fs-11);
  transition: all var(--dur-fast) var(--ease-default);
}
.ts-tool:hover { color: var(--c-text); border-color: var(--c-border-2); }
.ts-tool:disabled { opacity: 0.5; cursor: progress; }
.ts-tool-active {
  background: var(--c-primary-bg);
  border-color: var(--c-primary);
  color: var(--c-primary);
}
.ts-tool-ai {
  background: var(--c-primary);
  color: #fff;
  border-color: var(--c-primary);
}
.ts-tool-ai:hover:not(:disabled) { background: var(--c-primary-hover); border-color: var(--c-primary-hover); }
.ts-spin { animation: ts-spin 1s linear infinite; }
@keyframes ts-spin { to { transform: rotate(360deg); } }
.ts-tool-spacer { flex: 1; }
.ts-tool-wrap { position: relative; display: inline-flex; }
.ts-tool-pop {
  position: absolute;
  top: calc(100% + 4px);
  left: 50%;
  transform: translateX(-50%);
  white-space: nowrap;
  padding: 3px var(--s-2);
  background: var(--c-purple);
  color: #fff;
  font-size: var(--fs-11);
  border-radius: var(--r-sm);
  box-shadow: var(--sh-2);
  pointer-events: none;
  z-index: 5;
  animation: ts-pulse 1.6s ease-in-out infinite;
}
.ts-tool-pop::before {
  content: '';
  position: absolute;
  bottom: 100%;
  left: 50%;
  transform: translateX(-50%);
  border: 4px solid transparent;
  border-bottom-color: var(--c-purple);
}
@keyframes ts-pulse {
  0%, 100% { opacity: 1; transform: translate(-50%, 0); }
  50% { opacity: 0.75; transform: translate(-50%, -2px); }
}
.ts-zoom-label {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  margin-right: var(--s-1);
}

.ts-scroll {
  overflow-x: auto;
  overflow-y: hidden;
  scrollbar-width: thin;
  scrollbar-color: var(--c-border-2) transparent;
}
.ts-scroll::-webkit-scrollbar { height: 6px; }
.ts-scroll::-webkit-scrollbar-track { background: transparent; }
.ts-scroll::-webkit-scrollbar-thumb {
  background: var(--c-border-2);
  border-radius: 999px;
}
.ts-scale {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
}

.ts-ruler {
  position: relative;
  height: 14px;
  margin-left: 2px;
  border-bottom: 1px solid var(--c-border);
}
.ts-tick {
  position: absolute;
  top: 0;
  font-family: var(--font-mono);
  font-size: 10px;
  color: var(--c-text-3);
  transform: translateX(-50%);
}
.ts-tick-major { color: var(--c-text-2); font-weight: 600; }

.ts-track {
  position: relative;
  height: 56px;
  border-radius: var(--r-sm);
  overflow: hidden;
  cursor: pointer;
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  user-select: none;
}
.ts-track-range {
  cursor: crosshair;
  outline: 1px dashed var(--c-purple);
  outline-offset: -2px;
  box-shadow: 0 0 0 2px color-mix(in srgb, var(--c-purple) 18%, transparent);
}

.ts-filmstrip {
  position: absolute;
  inset: 0;
  display: flex;
}
.ts-frame {
  flex: 1;
  border-right: 1px solid rgba(255, 255, 255, 0.4);
}

.ts-band {
  position: absolute;
  top: 0;
  bottom: 0;
  background: rgba(232, 146, 0, 0.35);
  border-left: 2px solid var(--c-warning);
  border-right: 2px solid var(--c-warning);
  cursor: pointer;
  display: flex;
  align-items: flex-start;
  padding: 2px 4px;
  pointer-events: auto;
}
.ts-band:hover { background: rgba(232, 146, 0, 0.55); }
.ts-band-manual {
  background: rgba(44, 123, 196, 0.3);
  border-left-color: var(--c-info);
  border-right-color: var(--c-info);
}
.ts-band-manual:hover { background: rgba(44, 123, 196, 0.5); }
.ts-band-label {
  font-size: 10px;
  color: #fff;
  font-weight: 600;
  text-shadow: 0 1px 2px rgba(0, 0, 0, 0.4);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ts-selection {
  position: absolute;
  top: 0;
  bottom: 0;
  background: rgba(88, 86, 214, 0.3);
  border: 1px dashed var(--c-purple);
  pointer-events: none;
}

.ts-playhead {
  position: absolute;
  top: 0;
  bottom: 0;
  width: 2px;
  background: var(--c-primary);
  pointer-events: none;
  box-shadow: 0 0 0 1px rgba(255, 255, 255, 0.6);
}
.ts-playhead-mini { background: var(--c-primary); opacity: 0.7; }

.ts-wave {
  position: relative;
  display: flex;
  align-items: flex-end;
  gap: 1px;
  height: 32px;
  padding: 0 1px;
  background: var(--c-surface-2);
  border-radius: var(--r-sm);
  border: 1px solid var(--c-border);
}
.ts-wave-bar {
  flex: 1;
  background: var(--c-info);
  opacity: 0.6;
  border-radius: 1px;
}
</style>
