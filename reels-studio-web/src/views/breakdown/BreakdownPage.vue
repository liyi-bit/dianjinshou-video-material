<script setup lang="ts">
/**
 * P05 · 拉片工作台 · 第二版
 *
 * 五区布局：左模式栏 / 中左属性面板 / 中右播放器 / 右待拉片队列 + 底部时间轴。
 * 功能：
 * - AI 爆点分析(全片 / 带选区)
 * - 状态跨刷新恢复(running / failed)
 * - 底部 AI 按钮与侧栏 ✨ 同源
 * - 选区工具:拖轨道 → 浮层"标为爆点 / AI 解析此区间"
 * - 爆点内联编辑 / 删除 / 评论
 */
import { computed, onBeforeUnmount, provide, ref, shallowRef, watch, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useQuery } from '@tanstack/vue-query'
import {
  Loader2,
  Play,
  Pause,
  ArrowLeft,
  AlertCircle,
} from 'lucide-vue-next'
import type Player from 'video.js/dist/types/player'
import { getAssetDetail } from '@/api/asset'
import { useAuthStore } from '@/stores/auth'
import { useHotspotAnalyze } from './composables/useHotspotAnalyze'
import HotspotPanel from './components/HotspotPanel.vue'
import TimelineStrip, { type TimelineTool } from './components/TimelineStrip.vue'
import PendingQueue from './components/PendingQueue.vue'
import SelectionPopover from './components/SelectionPopover.vue'
import type { HotspotUpsertRequest } from '@/api/breakdown'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const currentUserId = computed(() => authStore.user?.id ?? null)

const assetIdNum = computed(() => {
  const raw = route.params.assetId
  const v = Number(Array.isArray(raw) ? raw[0] : raw)
  return Number.isFinite(v) && v > 0 ? v : null
})

// ── 素材详情 ──
const detailQ = useQuery({
  queryKey: ['breakdown-asset', assetIdNum],
  enabled: computed(() => assetIdNum.value != null),
  queryFn: async () => {
    const id = assetIdNum.value
    if (id == null) return null
    const res = await getAssetDetail(id)
    return res.data.data
  },
  staleTime: 30_000,
})

const asset = computed(() => detailQ.data.value ?? null)
const durationSec = computed(() => Number(asset.value?.duration ?? 0) || 0)

// ── video.js 生命周期 ──
const videoEl = ref<HTMLVideoElement | null>(null)
const player = shallowRef<Player | null>(null)
const playing = ref(false)
const currentSec = ref(0)

type VideoJsModule = typeof import('video.js')
let videojsModulePromise: Promise<VideoJsModule> | null = null
function loadVideoJs(): Promise<VideoJsModule> {
  if (!videojsModulePromise) {
    videojsModulePromise = Promise.all([
      import('video.js'),
      import('video.js/dist/video-js.css'),
    ]).then(([m]) => m as unknown as VideoJsModule)
  }
  return videojsModulePromise
}

function disposePlayer() {
  if (player.value) {
    player.value.dispose()
    player.value = null
  }
}

async function mountPlayer() {
  const a = asset.value
  if (!a || !a.playbackUrl) return
  await nextTick()
  if (!videoEl.value) return
  if (player.value) {
    player.value.src({ src: a.playbackUrl, type: a.mimeType || 'video/mp4' })
    if (a.thumbnailUrl) player.value.poster(a.thumbnailUrl)
    return
  }
  const { default: videojs } = await loadVideoJs()
  if (!videoEl.value) return
  player.value = videojs(videoEl.value, {
    controls: true,
    preload: 'metadata',
    fill: true,
    playbackRates: [0.5, 0.75, 1, 1.25, 1.5, 2],
    poster: a.thumbnailUrl ?? undefined,
    sources: [{ src: a.playbackUrl, type: a.mimeType || 'video/mp4' }],
    userActions: { doubleClick: false },
  })
  player.value.on('play', () => { playing.value = true })
  player.value.on('pause', () => { playing.value = false })
  player.value.on('timeupdate', () => {
    const t = player.value?.currentTime?.()
    if (typeof t === 'number') currentSec.value = t
  })
}

watch(asset, () => { mountPlayer() })
onBeforeUnmount(disposePlayer)

function togglePlay() {
  const p = player.value
  if (!p) return
  if (p.paused()) p.play()
  else p.pause()
}

function seekToMs(ms: number) {
  const p = player.value
  if (!p) return
  p.currentTime(ms / 1000)
}

// ── AI 爆点分析 + 爆点 CRUD ──
const {
  hotspots,
  start: startHotspotAnalyze,
  starting: hotspotStarting,
  status: hotspotStatus,
  progress: hotspotProgress,
  progressMessage: hotspotProgressMessage,
  errorMessage: hotspotErrorMessage,
  rangeStartMs: hotspotRangeStartMs,
  rangeEndMs: hotspotRangeEndMs,
  isRunning: hotspotIsRunning,
  createManual,
  patchHotspot,
  removeHotspot,
} = useHotspotAnalyze(() => assetIdNum.value)

// ── Toast ──
const toastMsg = ref<string | null>(null)
let toastTimer: number | undefined
function showToast(msg: string) {
  toastMsg.value = msg
  if (toastTimer) window.clearTimeout(toastTimer)
  toastTimer = window.setTimeout(() => (toastMsg.value = null), 2200)
}
provide<(msg: string) => void>('breakdown:toast', showToast)

async function onPatchHotspot(hotspotId: string, req: HotspotUpsertRequest) {
  await patchHotspot(hotspotId, req)
  showToast('爆点已更新')
}

// 失败态只通过 toast 提醒,不再占用面板
watch(hotspotStatus, (s, prev) => {
  if (s === 'failed' && prev !== 'failed') {
    showToast(`AI 分析失败:${hotspotErrorMessage.value || '未知错误'}`)
  } else if (s === 'completed' && prev !== 'completed') {
    showToast('AI 分析完成')
  }
})
async function onRemoveHotspot(hotspotId: string) {
  await removeHotspot(hotspotId)
  showToast('爆点已删除')
}

// ── 时间线工具模式 ──
const timelineTool = ref<TimelineTool>(null)
const timelineRef = ref<InstanceType<typeof TimelineStrip> | null>(null)

// ── 选区浮层 ──
const popover = ref<{
  left: number
  top: number
  startMs: number
  endMs: number
} | null>(null)

function onSelectionEnd(payload: { startMs: number; endMs: number; clientX: number; clientY: number }) {
  popover.value = {
    left: payload.clientX,
    top: payload.clientY - 10,
    startMs: payload.startMs,
    endMs: payload.endMs,
  }
}

function closePopover() {
  popover.value = null
  timelineRef.value?.clearSelection()
}

async function onPopoverMark() {
  if (!popover.value) return
  const { startMs, endMs } = popover.value
  await createManual({
    startMs,
    endMs,
    title: '手动标记',
    tags: [],
  })
  closePopover()
}

async function onPopoverAnalyze() {
  if (!popover.value) return
  const { startMs, endMs } = popover.value
  await startHotspotAnalyze({ startMs, endMs })
  closePopover()
}

// 点击空白关浮层
let _popoverClickHandler: ((e: MouseEvent) => void) | null = null
watch(popover, (p) => {
  if (_popoverClickHandler) {
    window.removeEventListener('click', _popoverClickHandler, { capture: true })
    _popoverClickHandler = null
  }
  if (!p) return
  _popoverClickHandler = (e: MouseEvent) => {
    const t = e.target as HTMLElement
    if (t.closest('.sp-root')) return
    closePopover()
    _popoverClickHandler = null
  }
  window.addEventListener('click', _popoverClickHandler, { capture: true, once: true })
})
onBeforeUnmount(() => {
  if (_popoverClickHandler) {
    window.removeEventListener('click', _popoverClickHandler, { capture: true })
    _popoverClickHandler = null
  }
})

// 评论锚点 —— 本版简单处理:创建零长度手动爆点并定位到它
async function onCommentAnchor(ms: number) {
  const created = await createManual({
    startMs: ms,
    endMs: Math.min(ms + 500, Math.round(durationSec.value * 1000)),
    title: '评论锚点',
    tags: [],
  })
  if (created) seekToMs(created.startMs)
}

// ── 视频矩形框选放大 ──
const zoomLevel = ref(1)
const zoomTx = ref(0)
const zoomTy = ref(0)
const zoomRect = ref<{ x: number; y: number; w: number; h: number } | null>(null)
const MAX_ZOOM = 8
const DRAG_THRESHOLD = 6

function resetZoom() {
  zoomLevel.value = 1
  zoomTx.value = 0
  zoomTy.value = 0
}

function onZoomMouseDown(e: MouseEvent) {
  if (e.button !== 0) return
  const viewport = e.currentTarget as HTMLElement
  const vp = viewport.getBoundingClientRect()
  const startX = e.clientX - vp.left
  const startY = e.clientY - vp.top
  let dragged = false

  const onMove = (ev: MouseEvent) => {
    const x = ev.clientX - vp.left
    const y = ev.clientY - vp.top
    const dx = x - startX
    const dy = y - startY
    if (!dragged && Math.hypot(dx, dy) > DRAG_THRESHOLD) {
      dragged = true
      ev.preventDefault()
    }
    if (dragged) {
      zoomRect.value = {
        x: Math.min(startX, x),
        y: Math.min(startY, y),
        w: Math.abs(dx),
        h: Math.abs(dy),
      }
    }
  }
  const onUp = () => {
    window.removeEventListener('mousemove', onMove)
    window.removeEventListener('mouseup', onUp)
    if (dragged && zoomRect.value) {
      applyRectZoom(zoomRect.value, vp.width, vp.height)
      // 屏蔽后续 click,防止 video.js 切换播放
      const swallow = (ev2: Event) => {
        ev2.stopImmediatePropagation()
        ev2.preventDefault()
        window.removeEventListener('click', swallow, true)
      }
      window.addEventListener('click', swallow, true)
    }
    zoomRect.value = null
  }
  window.addEventListener('mousemove', onMove)
  window.addEventListener('mouseup', onUp)
}

function applyRectZoom(rect: { x: number; y: number; w: number; h: number }, vwW: number, vwH: number) {
  if (rect.w < 20 || rect.h < 20) return
  // 当前变换:screen = stage * scale + t,反解出 stage-space 坐标
  const sOld = zoomLevel.value
  const txOld = zoomTx.value
  const tyOld = zoomTy.value
  const stageX = (rect.x - txOld) / sOld
  const stageY = (rect.y - tyOld) / sOld
  const stageW = rect.w / sOld
  const stageH = rect.h / sOld
  const sNew = Math.min(vwW / stageW, vwH / stageH, MAX_ZOOM)
  // 让 rect 左上角对齐到 viewport (0,0),再垂直/水平居中
  let txNew = -sNew * stageX
  let tyNew = -sNew * stageY
  const scaledW = stageW * sNew
  const scaledH = stageH * sNew
  txNew += (vwW - scaledW) / 2
  tyNew += (vwH - scaledH) / 2
  zoomLevel.value = sNew
  zoomTx.value = txNew
  zoomTy.value = tyNew
}

// 切素材时重置
watch(assetIdNum, () => resetZoom())

function onTimelineAiClick() {
  // 和侧栏 ✨ 同源:无选区则全片,有选区则按选区
  startHotspotAnalyze()
}

function goBack() {
  router.push({ name: 'library' })
}
</script>

<template>
  <div class="bw-page">
    <!-- ===== 顶栏 ===== -->
    <header class="bw-topbar">
      <button type="button" class="bw-back" @click="goBack">
        <ArrowLeft :size="16" :stroke-width="1.5" />
        返回
      </button>
      <div class="bw-topbar-title">
        <span class="bw-topbar-eyebrow">P05 · 拉片工作台</span>
        <span class="bw-topbar-name">{{ asset?.title || '加载中…' }}</span>
      </div>
      <div class="bw-topbar-meta">
        <span v-if="asset?.duration">时长 {{ asset.duration }}s</span>
        <span v-if="asset?.resolution">{{ asset.resolution }}</span>
      </div>
    </header>

    <!-- ===== 主体四区 ===== -->
    <div class="bw-layout">
      <!-- 左 · 爆点属性面板 -->
      <aside class="bw-attr">
        <HotspotPanel
          :hotspots="hotspots"
          :is-running="hotspotIsRunning"
          :starting="hotspotStarting"
          :progress="hotspotProgress"
          :progress-message="hotspotProgressMessage"
          :error-message="hotspotErrorMessage"
          :status="hotspotStatus"
          :range-start-ms="hotspotRangeStartMs"
          :range-end-ms="hotspotRangeEndMs"
          :current-user-id="currentUserId"
          @start="(opts) => startHotspotAnalyze(opts)"
          @seek="seekToMs"
          @patch="onPatchHotspot"
          @remove="onRemoveHotspot"
        />
      </aside>

      <!-- 中右 · 播放器 -->
      <main class="bw-center">
        <div class="bw-player-wrap">
          <div v-if="!asset?.playbackUrl" class="bw-player-empty">
            <Loader2 v-if="detailQ.isLoading.value" :size="20" :stroke-width="1.5" class="bw-spin" />
            <div v-else-if="detailQ.isError.value" class="bw-player-error">
              <AlertCircle :size="20" :stroke-width="1.5" />
              <span>加载失败</span>
              <button class="btn-secondary btn-sm" @click="detailQ.refetch()">重试</button>
            </div>
            <span v-else>素材未就绪 · 暂无可播放的视频源</span>
          </div>
          <div
            v-else
            class="bw-zoom-viewport"
            :class="{ 'bw-zoom-active': zoomLevel > 1 }"
            @mousedown="onZoomMouseDown"
            @dblclick="resetZoom"
          >
            <div
              class="bw-player-stage"
              :style="{
                transform: `translate(${zoomTx}px, ${zoomTy}px) scale(${zoomLevel})`,
                transformOrigin: '0 0',
              }"
            >
              <video ref="videoEl" class="video-js vjs-default-skin bw-video" playsinline />
            </div>
            <div
              v-if="zoomRect"
              class="bw-zoom-rect"
              :style="{
                left: `${zoomRect.x}px`,
                top: `${zoomRect.y}px`,
                width: `${zoomRect.w}px`,
                height: `${zoomRect.h}px`,
              }"
            />
            <div v-if="zoomLevel > 1" class="bw-zoom-hint">双击还原</div>
          </div>
        </div>

        <div class="bw-player-bar">
          <button type="button" class="bw-play-btn" @click="togglePlay">
            <component :is="playing ? Pause : Play" :size="16" :stroke-width="1.5" />
          </button>
          <span class="bw-time">
            {{ Math.floor(currentSec).toString().padStart(2, '0') }}.{{ Math.floor((currentSec * 10) % 10) }}s
            <span class="bw-time-sep">/</span>
            {{ durationSec.toFixed(1) }}s
          </span>
          <span class="bw-time-divider" />
          <span class="bw-asset-id" v-if="asset">{{ asset.assetId }}</span>
        </div>
      </main>

      <!-- 右 · 待拉片队列 -->
      <PendingQueue
        :current-asset-id="assetIdNum"
        :current-asset="asset"
      />
    </div>

    <!-- ===== 底部 · 时间轴 ===== -->
    <TimelineStrip
      ref="timelineRef"
      :duration-sec="durationSec"
      :current-sec="currentSec"
      :hotspots="hotspots"
      :tool="timelineTool"
      :ai-busy="hotspotIsRunning || hotspotStarting"
      @update:tool="(t) => (timelineTool = t)"
      @seek="seekToMs"
      @ai-analyze="onTimelineAiClick"
      @selection-end="onSelectionEnd"
      @comment-anchor="onCommentAnchor"
    />

    <SelectionPopover
      v-if="popover"
      :left="popover.left"
      :top="popover.top"
      :start-ms="popover.startMs"
      :end-ms="popover.endMs"
      :busy="hotspotStarting"
      @mark="onPopoverMark"
      @analyze="onPopoverAnalyze"
      @cancel="closePopover"
    />

    <Transition name="bw-toast">
      <div v-if="toastMsg" class="bw-toast">{{ toastMsg }}</div>
    </Transition>
  </div>
</template>

<style scoped>
.bw-page {
  position: relative;
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  background: var(--c-bg);
  gap: var(--s-3);
  padding: var(--s-4);
}

.bw-toast {
  position: fixed;
  left: 50%;
  bottom: 32px;
  transform: translateX(-50%);
  z-index: 100;
  padding: var(--s-2) var(--s-4);
  background: var(--c-text);
  color: var(--c-surface);
  font-size: var(--fs-13);
  border-radius: var(--r-md);
  box-shadow: var(--sh-3);
}
.bw-toast-enter-from,
.bw-toast-leave-to {
  opacity: 0;
  transform: translate(-50%, 8px);
}
.bw-toast-enter-active,
.bw-toast-leave-active {
  transition: opacity var(--dur-fast) var(--ease-default),
    transform var(--dur-fast) var(--ease-default);
}

.bw-topbar {
  display: flex;
  align-items: center;
  gap: var(--s-4);
  padding: var(--s-3) var(--s-4);
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  box-shadow: var(--sh-1);
}

.bw-back {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-1) var(--s-3);
  border-radius: var(--r-sm);
  border: 1px solid var(--c-border);
  background: var(--c-surface-2);
  color: var(--c-text-2);
  font-size: var(--fs-12);
  transition: all var(--dur-fast) var(--ease-default);
}
.bw-back:hover { color: var(--c-text); border-color: var(--c-border-2); }

.bw-topbar-title {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-width: 0;
}
.bw-topbar-eyebrow {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  letter-spacing: 0.04em;
}
.bw-topbar-name {
  font-size: var(--fs-15);
  font-weight: 600;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.bw-topbar-meta {
  display: flex;
  gap: var(--s-3);
  font-size: var(--fs-12);
  color: var(--c-text-2);
}

.bw-layout {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: 320px 1fr 280px;
  gap: var(--s-3);
}

/* ── 左侧属性面板 ── */
.bw-attr {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}

/* ── 中右播放器 ── */
.bw-center {
  display: flex;
  flex-direction: column;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  overflow: hidden;
  min-height: 0;
}
.bw-player-wrap {
  flex: 1;
  position: relative;
  background: var(--c-video-bg);
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 0;
}
.bw-zoom-viewport {
  position: absolute;
  inset: 0;
  overflow: hidden;
  cursor: crosshair;
  user-select: none;
}
.bw-zoom-viewport :deep(.video-js) {
  width: 100%;
  height: 100%;
}
.bw-zoom-rect {
  position: absolute;
  border: 1px dashed var(--c-purple);
  background: color-mix(in srgb, var(--c-purple) 14%, transparent);
  pointer-events: none;
}
.bw-zoom-hint {
  position: absolute;
  top: 8px;
  right: 8px;
  padding: 3px 8px;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  font-size: var(--fs-11);
  border-radius: var(--r-sm);
  pointer-events: none;
  backdrop-filter: blur(4px);
}
.bw-player-empty {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  color: var(--c-text-3);
  font-size: var(--fs-12);
}
.bw-player-error {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  color: var(--c-danger);
  font-size: var(--fs-12);
}
.bw-player-stage {
  position: absolute;
  inset: 0;
}
.bw-video {
  width: 100%;
  height: 100%;
}
.bw-spin { animation: bw-spin 1s linear infinite; }
@keyframes bw-spin { to { transform: rotate(360deg); } }

.bw-player-bar {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  padding: var(--s-2) var(--s-3);
  border-top: 1px solid var(--c-border);
  background: var(--c-surface-2);
}
.bw-play-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--c-primary);
  color: #fff;
  transition: background var(--dur-fast) var(--ease-default);
}
.bw-play-btn:hover { background: var(--c-primary-hover); }
.bw-time {
  font-family: var(--font-mono);
  font-size: var(--fs-12);
  color: var(--c-text-2);
}
.bw-time-sep { margin: 0 var(--s-1); color: var(--c-text-3); }
.bw-time-divider {
  flex: 1;
  height: 1px;
  background: var(--c-border);
}
.bw-asset-id {
  font-family: var(--font-mono);
  font-size: var(--fs-11);
  color: var(--c-text-3);
}
</style>
