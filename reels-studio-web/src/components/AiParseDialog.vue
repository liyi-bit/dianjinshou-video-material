<script setup lang="ts">
/**
 * AI 内容解析弹窗 · 对齐原型图
 *
 * 居中 Dialog + 表格布局，展示当前工作区所有 AI 解析任务。
 * 原型图：P04 素材详情面板 → AI 素材理解 · 任务弹窗
 */
import { computed, ref, watch, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { Sparkles, Loader2, X, Trash2, XCircle, Eraser, Download, Mic, Lightbulb, FileText, ExternalLink } from 'lucide-vue-next'
import {
  DialogRoot,
  DialogPortal,
  DialogOverlay,
  DialogContent,
  DialogTitle,
  DialogClose,
} from 'reka-ui'
import {
  listAiParseTasks,
  deleteAiParseTask,
  cancelAiParseTask,
  clearCompletedAiParseTasks,
} from '@/api/asset-ai-parse'
import type { AiParseTaskItem, AiTaskStatus } from '@/api/asset-ai-parse'
import { listHotspotTasks, deleteHotspotTask, clearCompletedHotspotTasks, type HotspotTaskListItem } from '@/api/breakdown'
import { formatDuration, formatFileSize } from '@/utils/format'

// V28:任务中心 5 个 tab,P1/P2/爆款解析全部独立
type TabKey = 'capture' | 'ai' | 'transcript' | 'hotspot' | 'all' | 'script-gen'

/** 统一任务行(把 AI 解析任务和爆款任务规范化到同一形状,方便单表渲染) */
type UnifiedLevel = 'CAPTURE' | 'P0' | 'P1' | 'P2' | 'HOTSPOT' | 'SCRIPT_GEN'
interface UnifiedTask {
  taskId: string
  assetId: number
  assetName: string
  thumbnailUrl: string | null
  level: UnifiedLevel
  engine: string | null
  status: AiTaskStatus
  errorMessage: string | null
  progress: number | null
  progressMessage: string | null
  startedAt: string | null
  finishedAt: string | null
  format: string | null
  duration: number | null
  resolution: string | null
  fileSize: number | null
  sourceUrl: string | null
}

const props = withDefaults(defineProps<{ open: boolean; initialTab?: TabKey }>(), {
  initialTab: 'capture',
})
const emit = defineEmits<{
  (e: 'update:open', v: boolean): void
}>()

const queryClient = useQueryClient()
const router = useRouter()

const tab = ref<TabKey>(props.initialTab)
watch(() => props.open, (v) => { if (v) tab.value = props.initialTab })
watch(() => props.initialTab, (v) => { if (v) tab.value = v })

function tabToLevel(t: TabKey): string | undefined {
  if (t === 'capture') return 'CAPTURE'
  if (t === 'ai') return 'P2'
  if (t === 'transcript') return 'P1'
  if (t === 'script-gen') return 'SCRIPT_GEN'
  if (t === 'hotspot') return undefined  // 走另一套 query
  return undefined
}

// 有 pending/running 任务时才需要轮询，否则停止
const aiHasActive = ref(false)
const hotspotHasActive = ref(false)

/** AI 解析任务 query(覆盖 capture/ai/transcript/all 4 个 tab) */
const aiListQ = useQuery({
  queryKey: ['ai-parse-dialog-tasks', tab],
  enabled: computed(() => props.open && tab.value !== 'hotspot'),
  queryFn: async () => {
    const res = await listAiParseTasks({ status: 'all', pageSize: 200, level: tabToLevel(tab.value) })
    return res.data.data
  },
  refetchInterval: computed(() => {
    if (!props.open || tab.value === 'hotspot') return false
    return aiHasActive.value ? 2_000 : false
  }),
  staleTime: 0,
})

/** 爆款解析任务 query(只在 hotspot tab 启用) */
const hotspotListQ = useQuery({
  queryKey: ['hotspot-dialog-tasks'],
  enabled: computed(() => props.open && tab.value === 'hotspot'),
  queryFn: async () => {
    const res = await listHotspotTasks({ status: 'all', pageSize: 200 })
    return res.data.data
  },
  refetchInterval: computed(() => {
    if (!props.open || tab.value !== 'hotspot') return false
    return hotspotHasActive.value ? 2_000 : false
  }),
  staleTime: 0,
})

// 打开时立即拉取(切 tab 时各 query 自动重拉)
watch(() => props.open, (v) => {
  if (v) {
    if (tab.value === 'hotspot') hotspotListQ.refetch()
    else aiListQ.refetch()
  }
})
watch(tab, (v) => {
  if (!props.open) return
  if (v === 'hotspot') hotspotListQ.refetch()
  else aiListQ.refetch()
})

// 每次拿到新数据后更新 hasActive，驱动轮询开关
watch(() => aiListQ.data.value, (data) => {
  aiHasActive.value = (data?.items ?? []).some(
    t => t.status === 'pending' || t.status === 'running',
  )
})
watch(() => hotspotListQ.data.value, (data) => {
  hotspotHasActive.value = (data?.items ?? []).some(
    t => t.status === 'pending' || t.status === 'running',
  )
})

function aiToUnified(t: AiParseTaskItem): UnifiedTask {
  return {
    taskId: t.taskId,
    assetId: t.assetId,
    assetName: t.assetName,
    thumbnailUrl: t.thumbnailUrl,
    level: t.level as UnifiedLevel,
    engine: t.engine,
    status: t.status,
    errorMessage: t.errorMessage,
    progress: t.progress ?? null,
    progressMessage: t.progressMessage ?? null,
    startedAt: t.startedAt,
    finishedAt: t.finishedAt,
    format: t.format,
    duration: t.duration,
    resolution: t.resolution,
    fileSize: t.fileSize,
    sourceUrl: t.sourceUrl,
  }
}
function hotspotToUnified(h: HotspotTaskListItem): UnifiedTask {
  return {
    taskId: h.taskId,
    assetId: h.assetId,
    assetName: h.assetName ?? `素材 #${h.assetId}`,
    thumbnailUrl: h.thumbnailUrl,
    level: 'HOTSPOT',
    engine: null,
    status: h.status as AiTaskStatus,
    errorMessage: h.errorMessage,
    progress: h.progress ?? null,
    progressMessage: h.progressMessage ?? null,
    startedAt: h.startedAt,
    finishedAt: h.finishedAt,
    format: h.format,
    duration: h.duration,
    resolution: h.resolution,
    fileSize: h.fileSize,
    sourceUrl: null,
  }
}

const tasks = computed<UnifiedTask[]>(() => {
  if (tab.value === 'hotspot') {
    return (hotspotListQ.data.value?.items ?? []).map(hotspotToUnified)
  }
  return (aiListQ.data.value?.items ?? []).map(aiToUnified)
})

const isLoading = computed(
  () => (tab.value === 'hotspot' ? hotspotListQ.isLoading.value : aiListQ.isLoading.value),
)
const totalCount = computed(() => tasks.value.length)
const completedCount = computed(() =>
  tasks.value.filter(t => t.status === 'completed' || t.status === 'cancelled' || t.status === 'failed').length,
)
const runningCount = computed(() =>
  tasks.value.filter(t => t.status === 'running' || t.status === 'pending').length,
)
const progressPercent = computed(() =>
  totalCount.value > 0 ? Math.round((completedCount.value / totalCount.value) * 100) : 0,
)
const isProcessing = computed(() => runningCount.value > 0)
const hasCompletedOrCancelled = computed(() =>
  tasks.value.some(t => t.status === 'completed' || t.status === 'cancelled' || t.status === 'failed'),
)

// ─── 实时计时器 ───
const now = ref(Date.now())
let timerHandle: ReturnType<typeof setInterval> | null = null

// FE-001:加 immediate,确保父组件初始就传 open=true 时也启动计时器,
// 否则「耗时」列会停在挂载瞬间的时间点不动,直到用户先关再开。
watch(() => props.open, (v) => {
  if (v) {
    now.value = Date.now()
    if (timerHandle) clearInterval(timerHandle)
    timerHandle = setInterval(() => { now.value = Date.now() }, 1000)
  } else if (timerHandle) {
    clearInterval(timerHandle)
    timerHandle = null
  }
}, { immediate: true })

onBeforeUnmount(() => {
  if (timerHandle) clearInterval(timerHandle)
})

function formatElapsed(seconds: number): string {
  if (seconds < 60) return `${seconds}s`
  const m = Math.floor(seconds / 60)
  const s = seconds % 60
  return `${m}m ${String(s).padStart(2, '0')}s`
}

function elapsedText(t: UnifiedTask): string {
  if (t.status === 'running' && t.startedAt) {
    const elapsed = Math.max(0, Math.floor((now.value - new Date(t.startedAt).getTime()) / 1000))
    return formatElapsed(elapsed)
  }
  if ((t.status === 'completed' || t.status === 'failed' || t.status === 'cancelled')
      && t.startedAt && t.finishedAt) {
    const elapsed = Math.max(0, Math.floor(
      (new Date(t.finishedAt).getTime() - new Date(t.startedAt).getTime()) / 1000,
    ))
    return formatElapsed(elapsed)
  }
  return ''
}

// ─── 状态 ───
function statusLabel(s: AiTaskStatus, level?: string | null): string {
  let runningLabel = '解析中'
  if (level === 'CAPTURE') runningLabel = '采集中'
  else if (level === 'P1') runningLabel = '提取中'
  else if (level === 'HOTSPOT') runningLabel = '分析中'
  const map: Record<AiTaskStatus, string> = {
    pending: '排队中',
    running: runningLabel,
    completed: '已完成',
    failed: '失败',
    cancelled: '已取消',
  }
  return map[s]
}

function statusClass(s: AiTaskStatus): string {
  return `apd-st-${s}`
}

function fileTypeLabel(format: string | null): string {
  if (!format) return '—'
  const f = format.toLowerCase()
  if (['mp4', 'mov', 'avi', 'mkv', 'flv', 'webm', 'wmv'].includes(f)) return '视频'
  if (['mp3', 'wav', 'aac', 'flac', 'ogg'].includes(f)) return '音频'
  if (['jpg', 'jpeg', 'png', 'gif', 'webp', 'bmp', 'svg'].includes(f)) return '图片'
  return f.toUpperCase()
}

// 引擎 code 直接显示（自由模型名称模式，无需字典映射）
function engineLabel(code: string | null): string {
  if (!code) return ''
  // 兼容旧 yunwu-xxx 格式：去掉前缀
  return code.startsWith('yunwu-') ? code.slice('yunwu-'.length) : code
}

/** P3.6 · 从 sourceUrl 推断采集任务来源(抖音 / 小红书 / B站 / ...) */
function sourceLabel(t: UnifiedTask): string {
  if (t.level !== 'CAPTURE') return fileTypeLabel(t.format)
  const url = t.sourceUrl || ''
  if (/douyin\.com|iesdouyin\.com/i.test(url)) return '抖音'
  if (/tiktok\.com/i.test(url)) return 'TikTok'
  if (/xiaohongshu\.com|xhslink\.com/i.test(url)) return '小红书'
  if (/bilibili\.com|b23\.tv/i.test(url)) return 'B站'
  if (/kuaishou\.com/i.test(url)) return '快手'
  if (/youtube\.com|youtu\.be/i.test(url)) return 'YouTube'
  return '通用'
}

/** Tab badge — 仅当前 tab 显示 active 数量(切其他 tab 后无法准确显示其他 tab 数据) */
const activeBadgeCount = computed(
  () => tasks.value.filter(t => t.status === 'pending' || t.status === 'running').length,
)

function durationAndRes(t: UnifiedTask): string {
  const parts: string[] = []
  if (t.duration != null) parts.push(formatDuration(t.duration))
  if (t.resolution) parts.push(t.resolution)
  return parts.join(' · ') || '—'
}

function fileSizeText(t: UnifiedTask): string {
  return t.fileSize != null ? formatFileSize(t.fileSize) : '—'
}

// ─── 操作 ───
function invalidateActive() {
  if (tab.value === 'hotspot') {
    queryClient.invalidateQueries({ queryKey: ['hotspot-dialog-tasks'] })
  } else {
    queryClient.invalidateQueries({ queryKey: ['ai-parse-dialog-tasks'] })
  }
}

async function onDelete(t: UnifiedTask) {
  try {
    if (t.level === 'HOTSPOT') {
      await deleteHotspotTask(t.taskId)
    } else {
      await deleteAiParseTask(t.taskId)
    }
    invalidateActive()
  } catch {
    // 静默
  }
}

async function onCancel(t: UnifiedTask) {
  if (t.level === 'HOTSPOT') return  // hotspot 暂不支持取消
  try {
    await cancelAiParseTask(t.taskId)
    invalidateActive()
  } catch {
    // 静默
  }
}

async function onClearCompleted() {
  try {
    if (tab.value === 'hotspot') {
      await clearCompletedHotspotTasks()
    } else {
      await clearCompletedAiParseTasks()
    }
    invalidateActive()
  } catch {
    // 静默
  }
}

function close() {
  emit('update:open', false)
}
</script>

<template>
  <DialogRoot :open="props.open" @update:open="(v) => emit('update:open', v)">
    <DialogPortal>
      <DialogOverlay class="apd-overlay" />
      <DialogContent class="apd-content">
        <!-- Header -->
        <header class="apd-head">
          <div class="apd-title">
            <Sparkles :size="18" :stroke-width="1.5" class="apd-title-icon" />
            <DialogTitle class="apd-title-text">任务中心</DialogTitle>
          </div>
          <div class="apd-head-actions">
            <button
              v-if="hasCompletedOrCancelled"
              type="button"
              class="apd-clear-btn"
              @click="onClearCompleted"
            >
              <Eraser :size="13" :stroke-width="1.5" />
              清除已结束
            </button>
            <DialogClose class="apd-close" aria-label="关闭">
              <X :size="16" :stroke-width="1.5" />
            </DialogClose>
          </div>
        </header>

        <!-- Tabs · V28 拆出 P1/P2/爆款独立 tab -->
        <div class="apd-tabs">
          <button
            type="button"
            class="apd-tab"
            :class="{ 'is-active': tab === 'capture' }"
            @click="tab = 'capture'"
          >
            <Download :size="14" :stroke-width="1.75" />
            采集任务
            <span v-if="tab === 'capture' && activeBadgeCount > 0" class="apd-tab-badge apd-tab-badge-capture">
              {{ activeBadgeCount }}
            </span>
          </button>
          <button
            type="button"
            class="apd-tab"
            :class="{ 'is-active': tab === 'ai' }"
            @click="tab = 'ai'"
          >
            <Sparkles :size="14" :stroke-width="1.75" />
            AI 解析
            <span v-if="tab === 'ai' && activeBadgeCount > 0" class="apd-tab-badge apd-tab-badge-ai">
              {{ activeBadgeCount }}
            </span>
          </button>
          <button
            type="button"
            class="apd-tab"
            :class="{ 'is-active': tab === 'transcript' }"
            @click="tab = 'transcript'"
          >
            <Mic :size="14" :stroke-width="1.75" />
            口播稿
            <span v-if="tab === 'transcript' && activeBadgeCount > 0" class="apd-tab-badge apd-tab-badge-ai">
              {{ activeBadgeCount }}
            </span>
          </button>
          <button
            type="button"
            class="apd-tab"
            :class="{ 'is-active': tab === 'hotspot' }"
            @click="tab = 'hotspot'"
          >
            <Lightbulb :size="14" :stroke-width="1.75" />
            爆款解析
            <span v-if="tab === 'hotspot' && activeBadgeCount > 0" class="apd-tab-badge apd-tab-badge-ai">
              {{ activeBadgeCount }}
            </span>
          </button>
          <button
            type="button"
            class="apd-tab"
            :class="{ 'is-active': tab === 'script-gen' }"
            @click="tab = 'script-gen'"
          >
            <FileText :size="14" :stroke-width="1.75" />
            脚本生成
            <span v-if="tab === 'script-gen' && activeBadgeCount > 0" class="apd-tab-badge apd-tab-badge-ai">
              {{ activeBadgeCount }}
            </span>
          </button>
          <button
            type="button"
            class="apd-tab"
            :class="{ 'is-active': tab === 'all' }"
            @click="tab = 'all'"
          >
            全部
          </button>
        </div>

        <!-- Table -->
        <div class="apd-table-wrap">
          <table v-if="tasks.length > 0" class="apd-table">
            <thead>
              <tr>
                <th class="apd-th-file">文件</th>
                <th>{{ tab === 'capture' ? '来源' : '类型' }}</th>
                <th>时长/尺寸</th>
                <th>文件大小</th>
                <th>状态</th>
                <th>耗时</th>
                <th class="apd-th-action">操作</th>
              </tr>
            </thead>
            <tbody>
              <template v-for="t in tasks" :key="t.taskId">
                <tr class="apd-row">
                  <td>
                    <div class="apd-cell-file">
                      <span v-if="t.status === 'running'" class="apd-file-icon">
                        <Loader2 :size="14" :stroke-width="1.5" class="apd-spin" />
                      </span>
                      <span v-else-if="t.status === 'completed'" class="apd-file-icon apd-icon-done">✓</span>
                      <span v-else-if="t.status === 'pending'" class="apd-file-icon apd-icon-queue">⏳</span>
                      <span v-else-if="t.status === 'cancelled'" class="apd-file-icon apd-icon-cancel">⊘</span>
                      <span v-else class="apd-file-icon apd-icon-fail">✗</span>
                      <span class="apd-file-name">{{ t.assetName || `素材 #${t.assetId}` }}</span>
                      <span
                        v-if="t.engine && (t.level === 'P1' || t.level === 'P2' || t.level === 'HOTSPOT')"
                        class="apd-engine-badge"
                        :title="t.engine"
                      >
                        {{ engineLabel(t.engine) }}
                      </span>
                    </div>
                  </td>
                  <td>{{ sourceLabel(t) }}</td>
                  <td>{{ durationAndRes(t) }}</td>
                  <td>{{ fileSizeText(t) }}</td>
                  <td class="apd-cell-status">
                    <span class="apd-status" :class="statusClass(t.status)">
                      {{ statusLabel(t.status, t.level) }}
                      <span
                        v-if="t.status === 'running' && t.progress != null && t.progress > 0"
                        class="apd-pct-inline"
                      >{{ t.progress }}%</span>
                    </span>
                    <div
                      v-if="t.status === 'running' && t.progress != null && t.progress > 0"
                      class="apd-progress-slim"
                    >
                      <div class="apd-progress-slim-fill" :style="{ width: `${t.progress}%` }" />
                    </div>
                  </td>
                  <td class="apd-cell-elapsed">{{ elapsedText(t) }}</td>
                <td class="apd-cell-action">
                  <!-- SCRIPT_GEN 完成：展示「查看脚本」 -->
                  <button
                    v-if="t.level === 'SCRIPT_GEN' && t.status === 'completed'"
                    type="button"
                    class="apd-action-btn apd-action-view"
                    title="前往脚本列表"
                    @click="router.push('/scripts')"
                  >
                    <ExternalLink :size="14" :stroke-width="1.5" />
                  </button>
                  <button
                    v-if="t.status === 'running' && t.level !== 'HOTSPOT'"
                    type="button"
                    class="apd-action-btn apd-action-cancel"
                    title="取消解析"
                    @click="onCancel(t)"
                  >
                    <XCircle :size="14" :stroke-width="1.5" />
                  </button>
                  <button
                    v-else-if="t.status !== 'running'"
                    type="button"
                    class="apd-action-btn apd-action-delete"
                    title="删除记录"
                    @click="onDelete(t)"
                  >
                    <Trash2 :size="14" :stroke-width="1.5" />
                  </button>
                  </td>
                </tr>
                <!-- 失败时内联展示错误原因 -->
                <tr
                  v-if="t.status === 'failed' && t.errorMessage"
                  class="apd-row apd-row-error"
                >
                  <td colspan="7" class="apd-error-cell">
                    <span class="apd-error-text">{{ t.errorMessage }}</span>
                  </td>
                </tr>
              </template>
            </tbody>
          </table>

          <!-- 空态 -->
          <div v-else-if="!isLoading" class="apd-empty">
            <Download v-if="tab === 'capture'" :size="20" :stroke-width="1.5" />
            <Mic v-else-if="tab === 'transcript'" :size="20" :stroke-width="1.5" />
            <Lightbulb v-else-if="tab === 'hotspot'" :size="20" :stroke-width="1.5" />
            <FileText v-else-if="tab === 'script-gen'" :size="20" :stroke-width="1.5" />
            <Sparkles v-else :size="20" :stroke-width="1.5" />
            <span v-if="tab === 'capture'">暂无采集任务 · 用浏览器插件采集抖音/小红书等视频后会显示在这里</span>
            <span v-else-if="tab === 'ai'">暂无 AI 解析任务</span>
            <span v-else-if="tab === 'transcript'">暂无口播稿提取任务</span>
            <span v-else-if="tab === 'hotspot'">暂无爆款解析任务 · 在拉片工作台触发 AI 爆点分析</span>
            <span v-else-if="tab === 'script-gen'">在素材详情页点击「AI 生成脚本」后，任务会出现在这里</span>
            <span v-else>暂无任务</span>
          </div>

          <!-- 加载中 -->
          <div v-if="isLoading && tasks.length === 0" class="apd-loading">
            <Loader2 :size="18" :stroke-width="1.5" class="apd-spin" />
            <span>加载中…</span>
          </div>
        </div>

        <!-- Progress bar -->
        <div v-if="tasks.length > 0" class="apd-progress-wrap">
          <div class="apd-progress-bar">
            <div class="apd-progress-fill" :style="{ width: `${progressPercent}%` }" />
          </div>
        </div>

        <!-- Footer -->
        <footer class="apd-foot">
          <span class="apd-foot-hint">ⓘ 关闭窗口不影响解析任务执行，可在任务列表中查看</span>
          <div class="apd-foot-actions">
            <span v-if="isProcessing" class="apd-foot-progress">
              解析中... {{ completedCount }}/{{ totalCount }}
            </span>
            <button type="button" class="apd-btn-bg" @click="close">
              后台运行
            </button>
          </div>
        </footer>
      </DialogContent>
    </DialogPortal>
  </DialogRoot>
</template>

<!--
  样式不用 scoped — reka-ui DialogPortal 将内容传送到 body，
  scoped 的 data-v-* 跨不了 Portal 边界。使用 .apd- 前缀避免冲突。
-->
<style>
/* ── Overlay ── */
.apd-overlay {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.3);
  z-index: 1000;
  animation: apd-fade-in var(--dur-default) var(--ease-default);
}

.apd-overlay[data-state='closed'] {
  animation: apd-fade-out 120ms var(--ease-default) forwards;
}

/* ── Content ── */
.apd-content {
  position: fixed;
  top: 50%;
  left: 50%;
  transform: translate(-50%, -50%);
  z-index: 1001;
  width: 960px;
  max-width: 94vw;
  max-height: 88vh;
  background: var(--c-surface);
  border-radius: var(--r-xl);
  box-shadow: var(--sh-4);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  animation: apd-in var(--dur-default) var(--ease-default);
}

.apd-content[data-state='closed'] {
  animation: apd-out 120ms var(--ease-default) forwards;
}

/* ── Header ── */
.apd-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--s-5) var(--s-6);
  border-bottom: 1px solid var(--c-border);
  flex-shrink: 0;
}

.apd-title {
  display: flex;
  align-items: center;
  gap: var(--s-2);
}

.apd-title-icon {
  color: var(--c-purple);
}

.apd-title-text {
  font-size: var(--fs-17);
  font-weight: 600;
  color: var(--c-text);
  margin: 0;
}

.apd-head-actions {
  display: flex;
  align-items: center;
  gap: var(--s-2);
}

.apd-clear-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 10px;
  background: transparent;
  border: 1px solid var(--c-border);
  color: var(--c-text-2);
  border-radius: var(--r-sm);
  font-size: var(--fs-11);
  font-family: inherit;
  cursor: pointer;
  transition: all var(--dur-fast);
  white-space: nowrap;
}

.apd-clear-btn:hover {
  background: var(--c-surface-2);
  border-color: var(--c-border-2);
  color: var(--c-text);
}

.apd-close {
  width: 28px;
  height: 28px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: none;
  background: transparent;
  color: var(--c-text-3);
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: all var(--dur-fast);
}

.apd-close:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}

/* ── Tabs (P3.6) ── */
.apd-tabs {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-3) var(--s-6) 0;
  border-bottom: 1px solid var(--c-border);
  flex-shrink: 0;
}
.apd-tab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 14px;
  background: transparent;
  border: none;
  border-bottom: 2px solid transparent;
  margin-bottom: -1px;
  color: var(--c-text-2);
  font-size: var(--fs-13);
  font-weight: 500;
  font-family: inherit;
  cursor: pointer;
  transition: all var(--dur-fast);
}
.apd-tab:hover {
  color: var(--c-text);
}
.apd-tab.is-active {
  color: var(--c-primary);
  border-bottom-color: var(--c-primary);
  font-weight: 600;
}
.apd-tab-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 18px;
  height: 18px;
  padding: 0 6px;
  border-radius: 999px;
  font-size: 10px;
  font-weight: 700;
  line-height: 1;
}
.apd-tab-badge-capture {
  background: var(--c-primary-bg);
  color: var(--c-primary);
}
.apd-tab-badge-ai {
  background: var(--c-purple-bg, rgba(139, 92, 246, 0.10));
  color: var(--c-purple);
}

/* ── Table ── */
.apd-table-wrap {
  flex: 1;
  min-height: 120px;
  max-height: 600px;
  overflow-y: auto;
  padding: 0 var(--s-6);
}

.apd-table {
  width: 100%;
  border-collapse: collapse;
  font-size: var(--fs-13);
}

.apd-table thead {
  position: sticky;
  top: 0;
  background: var(--c-surface);
  z-index: 1;
}

.apd-table th {
  text-align: left;
  font-weight: 500;
  color: var(--c-text-3);
  font-size: var(--fs-12);
  padding: var(--s-3) var(--s-3);
  border-bottom: 1px solid var(--c-border);
  white-space: nowrap;
}

.apd-th-file {
  width: 35%;
}

.apd-table td {
  padding: var(--s-3) var(--s-3);
  border-bottom: 1px solid var(--c-border);
  color: var(--c-text-2);
  white-space: nowrap;
}

/* template wrapper 导致 :last-child 不可靠，改由 error 行控制最后一行边框 */

/* File cell — inner div, not the td itself */
.apd-cell-file {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  max-width: 280px;
}

/* Status cell */
.apd-cell-status {
  white-space: nowrap;
}

.apd-file-icon {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  color: var(--c-purple);
}

.apd-icon-done {
  color: var(--c-success);
  font-weight: 600;
}

.apd-icon-queue {
  color: var(--c-text-3);
  font-size: var(--fs-12);
}

.apd-icon-fail {
  color: var(--c-danger);
  font-weight: 600;
}

.apd-icon-cancel {
  color: var(--c-text-3);
  font-weight: 600;
}

.apd-file-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--c-text);
}

.apd-engine-badge {
  display: inline-flex;
  align-items: center;
  margin-left: var(--s-2);
  padding: 1px 6px;
  font-size: var(--fs-11);
  color: var(--c-primary);
  background: var(--c-primary-bg);
  border: 1px solid var(--c-primary);
  border-radius: 999px;
  flex-shrink: 0;
  max-width: 160px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* Status */
.apd-status {
  font-weight: 500;
  font-size: var(--fs-12);
}

.apd-st-running {
  color: var(--c-purple);
  font-weight: 600;
}

.apd-st-completed {
  color: var(--c-success);
  font-weight: 600;
}

.apd-st-pending {
  color: var(--c-text-3);
}

.apd-st-failed {
  color: var(--c-danger);
}

/* 进度百分比内联于状态文字 */
.apd-pct-inline {
  font-size: var(--fs-11);
  color: var(--c-purple);
  font-variant-numeric: tabular-nums;
  margin-left: 4px;
}

/* 细进度条：2px 高，不撑大行高 */
.apd-progress-slim {
  height: 2px;
  background: var(--c-border);
  border-radius: 99px;
  overflow: hidden;
  margin-top: 3px;
  min-width: 60px;
  max-width: 100px;
}

.apd-progress-slim-fill {
  height: 100%;
  background: var(--c-purple);
  border-radius: 99px;
  transition: width 0.4s ease;
}

/* 失败错误行 */
.apd-row-error {
  background: color-mix(in srgb, var(--c-danger) 4%, transparent);
}

.apd-error-cell {
  padding: 4px 12px 8px !important;
  border-top: none !important;
}

.apd-error-text {
  font-size: var(--fs-11);
  color: var(--c-danger);
  line-height: 1.5;
  display: block;
}

.apd-st-cancelled {
  color: var(--c-text-3);
}

/* ── Elapsed time ── */
.apd-cell-elapsed {
  font-variant-numeric: tabular-nums;
  font-size: var(--fs-12);
  color: var(--c-text-2);
  white-space: nowrap;
}

/* ── Action column ── */
.apd-th-action {
  width: 50px;
  text-align: center;
}

.apd-cell-action {
  text-align: center;
}

.apd-action-btn {
  width: 26px;
  height: 26px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: none;
  background: transparent;
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: all var(--dur-fast);
  padding: 0;
}

.apd-action-delete {
  color: var(--c-text-3);
}

.apd-action-delete:hover {
  background: var(--c-danger-bg);
  color: var(--c-danger);
}

.apd-action-cancel {
  color: var(--c-warning);
}

.apd-action-cancel:hover {
  background: rgba(232, 146, 0, 0.1);
  color: var(--c-warning);
}

.apd-action-view {
  color: var(--c-primary);
}

.apd-action-view:hover {
  color: var(--c-primary);
  background: var(--c-primary-bg);
  border-color: var(--c-primary);
}

/* ── Empty / Loading ── */
.apd-empty,
.apd-loading {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  min-height: 120px;
  color: var(--c-text-3);
  font-size: var(--fs-13);
}

.apd-empty svg {
  color: var(--c-purple);
}

/* ── Progress bar ── */
.apd-progress-wrap {
  padding: var(--s-2) var(--s-6);
  flex-shrink: 0;
}

.apd-progress-bar {
  height: 4px;
  background: var(--c-border);
  border-radius: 2px;
  overflow: hidden;
}

.apd-progress-fill {
  height: 100%;
  background: linear-gradient(90deg, var(--c-purple), #5856D6);
  border-radius: 2px;
  transition: width 0.5s var(--ease-default);
}

/* ── Footer ── */
.apd-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--s-3) var(--s-6);
  border-top: 1px solid var(--c-border);
  flex-shrink: 0;
  gap: var(--s-3);
}

.apd-foot-hint {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  flex: 1;
  min-width: 0;
}

.apd-foot-actions {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  flex-shrink: 0;
}

.apd-foot-progress {
  font-size: var(--fs-12);
  font-weight: 600;
  color: var(--c-purple);
  white-space: nowrap;
}

.apd-btn-stop {
  background: transparent;
  border: 1px solid var(--c-border);
  color: var(--c-text-2);
  padding: 5px 14px;
  border-radius: var(--r-sm);
  font-size: var(--fs-11);
  cursor: pointer;
  transition: all var(--dur-fast);
}

.apd-btn-stop:hover {
  background: var(--c-surface-2);
  border-color: var(--c-border-2);
}

.apd-btn-bg {
  background: linear-gradient(135deg, #8B5CF6, #5856D6);
  border: none;
  color: #fff;
  padding: 5px 14px;
  border-radius: var(--r-sm);
  font-size: var(--fs-11);
  font-weight: 600;
  cursor: pointer;
  transition: opacity var(--dur-fast);
}

.apd-btn-bg:hover {
  opacity: 0.9;
}

/* ── Spin ── */
.apd-spin {
  animation: apd-rotate 0.8s linear infinite;
}

@keyframes apd-rotate {
  to { transform: rotate(360deg); }
}

@keyframes apd-fade-in {
  from { opacity: 0; }
  to { opacity: 1; }
}

@keyframes apd-fade-out {
  from { opacity: 1; }
  to { opacity: 0; }
}

@keyframes apd-in {
  from {
    opacity: 0;
    transform: translate(-50%, -50%) scale(0.96);
  }
  to {
    opacity: 1;
    transform: translate(-50%, -50%) scale(1);
  }
}

@keyframes apd-out {
  from {
    opacity: 1;
    transform: translate(-50%, -50%) scale(1);
  }
  to {
    opacity: 0;
    transform: translate(-50%, -50%) scale(0.96);
  }
}
</style>
