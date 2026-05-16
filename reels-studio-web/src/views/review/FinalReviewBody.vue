<script setup lang="ts">
/**
 * 成片审核内容区 · TASK-M2-009 · 任务 G(2026-04-14 视觉重写 v2)
 *
 * 设计参考:Frame.io / Linear / Vimeo Review · 极简留白
 * 设计系统参考:collab/design-system/DESIGN.md
 *
 * 布局:
 *   左栏(flex):视频 9:16 居中 + 横跨左栏的时间轴打点
 *   右栏(360px):
 *     - 顶部统计卡(总评分 + 批注)
 *     - 主卡(批注流 · 滚动 + 底部 verdict 操作条)
 *
 * 数据流:
 *   1. 用 review.targetId 拉 GET /v1/finals/{id} → videoUrl
 *   2. 视频播放时通过 timeupdate 实时更新 currentTime
 *   3. 暂停/任意时刻点「添加批注」→ 带 timestampSeconds 的批注表单
 *   4. POST /v1/reviews/{id}/comments → 父组件 refetch
 *   5. 批注列表按 timestampSeconds ASC 排列 · null 归入「总体批注」段
 *   6. V29 · review.score(1-5)由父组件 verdict 浮层填,这里只渲染右上总评分卡
 */
import { computed, ref } from 'vue'
import { useQuery, useMutation, useQueryClient } from '@tanstack/vue-query'
import {
  Play, Pause, MessageSquarePlus, Check, CornerDownRight,
  Send, CheckCircle2, XCircle, Loader2, Film, Star, Trash2,
} from 'lucide-vue-next'
import { getFinals } from '@/api/finals'
import { getScript } from '@/api/script'
import { addComment, resolveComment, deleteComment } from '@/api/review'
import type { ReviewDetailDTO, ReviewCommentDTO, CommentSeverity, ReviewVerdict } from '@/types/review'
import { SEVERITY_LABELS, VERDICT_LABELS } from '@/types/review'
import { AppTextarea } from '@/components/primitives'
import ScriptShotTimeline from './ScriptShotTimeline.vue'

const props = withDefaults(defineProps<{
  review: ReviewDetailDTO
  reviewId: number
  canComment: boolean
  canVerdict: boolean
  myId: number | null
  /** 任务 G:成片列表入口预览模式 → 不显示 verdict 按钮(默认 false,审核页正常显示) */
  hideVerdictActions?: boolean
}>(), {
  hideVerdictActions: false,
})

const emit = defineEmits<{
  (e: 'open-verdict', verdict: ReviewVerdict): void
  (e: 'refetch'): void
}>()

const qc = useQueryClient()

// ===== 拉取成片详情(获取 videoUrl) =====
const finalsQ = useQuery({
  queryKey: computed(() => ['finals-detail', props.review.targetId]),
  queryFn: () => getFinals(props.review.targetId).then((r) => r.data.data),
  staleTime: 60_000,
  retry: (n, err) => {
    const code = (err as { code?: number }).code
    if (code === 401002 || code === 403003 || code === 404012) return false
    return n < 1
  },
})

const videoUrl = computed(() => finalsQ.data.value?.videoUrl ?? null)
const durationSeconds = computed(() => finalsQ.data.value?.durationSeconds ?? 0)

// ===== 关联脚本(成片审核独有) =====
// review.scriptId 来自后端 JOIN finals.script_id;无脚本时面板不渲染。
const scriptQ = useQuery({
  queryKey: computed(() => ['script-detail-for-review', props.review.scriptId]),
  queryFn: () => getScript(props.review.scriptId!).then((r) => r.data.data),
  enabled: computed(() => props.review.scriptId != null),
  staleTime: 60_000,
  retry: (n, err) => {
    const code = (err as { code?: number }).code
    if (code === 401002 || code === 403003 || code === 404012) return false
    return n < 1
  },
})
const scriptShots = computed(() => scriptQ.data.value?.shots ?? [])
const scriptDetail = computed(() => scriptQ.data.value ?? null)

// ===== 视频播放器状态 =====
const videoEl = ref<HTMLVideoElement | null>(null)
const currentTime = ref(0)
const paused = ref(true)
const actualDuration = ref(0)

function onTimeUpdate() {
  if (videoEl.value) currentTime.value = videoEl.value.currentTime
}
function onDurationChange() {
  if (videoEl.value) actualDuration.value = videoEl.value.duration || 0
}
function onPlay()  { paused.value = false }
function onPause() { paused.value = true }

function togglePlay() {
  if (!videoEl.value) return
  if (videoEl.value.paused) videoEl.value.play()
  else                       videoEl.value.pause()
}

function seekTo(seconds: number) {
  if (!videoEl.value) return
  videoEl.value.currentTime = seconds
}

const displayDuration = computed(() =>
  actualDuration.value || durationSeconds.value || 0,
)

function fmtTime(s: number): string {
  if (!Number.isFinite(s)) return '0:00'
  const m = Math.floor(s / 60)
  const sec = Math.floor(s % 60)
  return `${m}:${sec.toString().padStart(2, '0')}`
}

// ===== 批注分组 =====
// timestampSeconds 存在 → 时间点批注(只取顶层) · null → 总体批注
const timedComments = computed(() => {
  const top = props.review.comments.filter(
    (c) => c.parentCommentId == null && c.timestampSeconds != null,
  )
  return [...top].sort((a, b) => (a.timestampSeconds ?? 0) - (b.timestampSeconds ?? 0))
})

const generalComments = computed(() =>
  props.review.comments.filter(
    (c) => c.parentCommentId == null && c.timestampSeconds == null,
  ),
)

const totalTopLevelComments = computed(
  () => timedComments.value.length + generalComments.value.length,
)

// 回复索引
const replies = computed(() => {
  const map = new Map<number, ReviewCommentDTO[]>()
  for (const c of props.review.comments) {
    if (c.parentCommentId == null) continue
    if (!map.has(c.parentCommentId)) map.set(c.parentCommentId, [])
    map.get(c.parentCommentId)!.push(c)
  }
  return map
})

// ===== 时间轴标记 =====
function markerPct(ts: number): number {
  const d = displayDuration.value
  if (!d || !Number.isFinite(ts)) return 0
  return Math.max(0, Math.min(100, (ts / d) * 100))
}

function severityClass(s: CommentSeverity): string {
  return s === 'critical' ? 'sev-critical' : s === 'positive' ? 'sev-positive' : 'sev-suggestion'
}

// ===== V29 评分展示 =====
const scoreDisplay = computed<string>(() =>
  props.review.score == null ? '—' : `${props.review.score}.0`,
)

// ===== 批注输入 =====
interface Draft {
  open: boolean
  timestampSeconds: number | null  // null → 总体批注
  text: string
  severity: CommentSeverity
}
const draft = ref<Draft>({ open: false, timestampSeconds: null, text: '', severity: 'suggestion' })

function openDraftAt(ts: number | null) {
  draft.value = {
    open: true,
    timestampSeconds: ts,
    text: '',
    severity: 'suggestion',
  }
}
function closeDraft() {
  draft.value.open = false
}

const addMutation = useMutation({
  mutationFn: () =>
    addComment(props.reviewId, {
      content:          draft.value.text.trim(),
      severity:         draft.value.severity,
      ...(draft.value.timestampSeconds != null
        ? { timestampSeconds: Math.round(draft.value.timestampSeconds * 1000) / 1000 }
        : {}),
    }),
  onSuccess: () => {
    closeDraft()
    qc.invalidateQueries({ queryKey: ['reviews'] })
    emit('refetch')
  },
})

function submitDraft() {
  if (!draft.value.text.trim()) return
  addMutation.mutate()
}

// 解决批注
const resolveMutation = useMutation({
  mutationFn: (commentId: number) => resolveComment(props.reviewId, commentId),
  onSuccess: () => {
    qc.invalidateQueries({ queryKey: ['reviews'] })
    emit('refetch')
  },
})

const deleteMutation = useMutation({
  mutationFn: (commentId: number) => deleteComment(commentId),
  onSuccess: () => {
    qc.invalidateQueries({ queryKey: ['reviews'] })
    emit('refetch')
  },
})

// ===== 时间显示 =====
function fmtDate(iso: string): string {
  return new Date(iso).toLocaleString('zh-CN', {
    month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit',
  })
}
</script>

<template>
  <div class="frb">
    <!-- ===== 左栏:视频舞台 + 时间轴 ===== -->
    <section class="frb-left">
      <!-- 视频舞台:大量留白居中 -->
      <div class="frb-stage">
        <div class="frb-video-wrap">
          <div v-if="finalsQ.isLoading.value" class="frb-video-placeholder">
            <Loader2 :size="28" :stroke-width="1.5" class="frb-spin" />
            <span>加载视频…</span>
          </div>
          <div v-else-if="!videoUrl" class="frb-video-placeholder">
            <Film :size="36" :stroke-width="1.5" />
            <span>待审成品</span>
          </div>
          <video
            v-else
            ref="videoEl"
            class="frb-video"
            :src="videoUrl"
            preload="metadata"
            @timeupdate="onTimeUpdate"
            @durationchange="onDurationChange"
            @play="onPlay"
            @pause="onPause"
          />

          <!-- 视频底部控制条(在黑色画框内) -->
          <div v-if="videoUrl" class="frb-controls">
            <button class="frb-play-btn" type="button" @click="togglePlay">
              <Play  v-if="paused"  :size="14" :stroke-width="1.5" />
              <Pause v-else          :size="14" :stroke-width="1.5" />
            </button>
            <span class="frb-time-display">
              {{ fmtTime(currentTime) }} / {{ fmtTime(displayDuration) }}
            </span>
            <span class="frb-speed">1x</span>
          </div>

        </div>
      </div>

      <!-- 时间轴打点(横跨左栏) -->
      <div class="frb-timeline-wrap">
        <div class="frb-timeline" @click="(e) => {
          const rect = (e.currentTarget as HTMLElement).getBoundingClientRect()
          const pct = (e.clientX - rect.left) / rect.width
          seekTo(pct * displayDuration)
        }">
          <!-- 当前播放位置(细蓝线,subtle) -->
          <div
            v-if="displayDuration > 0"
            class="frb-timeline-cursor"
            :style="{ left: markerPct(currentTime) + '%' }"
          />
          <!-- 批注打点 -->
          <button
            v-for="c in timedComments"
            :key="c.id"
            type="button"
            class="frb-marker"
            :class="severityClass(c.severity)"
            :style="{ left: markerPct(c.timestampSeconds!) + '%' }"
            :title="`[${fmtTime(c.timestampSeconds!)}] ${c.authorName}: ${c.content}`"
            @click.stop="seekTo(c.timestampSeconds!)"
          />
        </div>
      </div>

      <!-- ===== Inline 批注面板（时间轴下方固定区）===== -->
      <div v-if="canComment" class="frb-inline-panel">
        <!-- 关闭态：两个入口按钮 -->
        <template v-if="!draft.open">
          <button
            type="button"
            class="frb-panel-btn frb-panel-btn--primary"
            @click="openDraftAt(paused ? currentTime : null)"
          >
            <MessageSquarePlus :size="13" :stroke-width="1.5" />
            <span v-if="paused">在 {{ fmtTime(currentTime) }} 添加批注</span>
            <span v-else>添加批注</span>
          </button>
          <button
            type="button"
            class="frb-panel-btn frb-panel-btn--soft"
            @click="openDraftAt(null)"
          >
            总体批注
          </button>
        </template>

        <!-- 展开态：批注表单 -->
        <div v-else class="frb-panel-form">
          <!-- 头部：时间戳 + 严重度选择 -->
          <div class="frb-panel-form-head">
            <span v-if="draft.timestampSeconds != null" class="frb-panel-ts">
              <MessageSquarePlus :size="12" :stroke-width="1.5" />
              {{ fmtTime(draft.timestampSeconds) }}
            </span>
            <span v-else class="frb-panel-ts frb-panel-ts--general">
              <MessageSquarePlus :size="12" :stroke-width="1.5" />
              总体批注
            </span>
            <div class="frb-panel-sev-tabs">
              <button
                v-for="sv in (['suggestion', 'critical', 'positive'] as CommentSeverity[])"
                :key="sv"
                type="button"
                class="frb-panel-sev-tab"
                :class="{ 'frb-panel-sev-on': draft.severity === sv }"
                @click="draft.severity = sv"
              >{{ SEVERITY_LABELS[sv] }}</button>
            </div>
          </div>

          <!-- 输入区 -->
          <AppTextarea
            v-model="draft.text"
            placeholder="输入批注内容…"
            :rows="3"
            style="font-size:var(--fs-13)"
          />

          <!-- 操作按钮 -->
          <div class="frb-panel-actions">
            <button class="frb-panel-cancel" type="button" @click="closeDraft">取消</button>
            <button
              class="frb-panel-submit"
              type="button"
              :disabled="!draft.text.trim() || addMutation.isPending.value"
              @click="submitDraft"
            >
              <Loader2
                v-if="addMutation.isPending.value"
                :size="12"
                :stroke-width="1.75"
                class="frb-panel-spin"
              />
              <Send v-else :size="12" :stroke-width="1.5" />
              {{ addMutation.isPending.value ? '提交中…' : '提交批注' }}
            </button>
          </div>
        </div>
      </div>

    </section>

    <!-- ===== 右栏:统计卡 + 主卡(批注流 + verdict) ===== -->
    <aside class="frb-right">
      <!-- 顶部统计卡 -->
      <div class="frb-card frb-stat-card">
        <div class="frb-stat-pill">
          <span class="frb-stat-label">总评分</span>
          <div class="frb-stat-stars">
            <Star
              v-for="n in 5"
              :key="n"
              :size="13"
              :stroke-width="1.5"
              class="frb-rate-star"
              :class="{ 'frb-rate-on': (props.review.score ?? 0) >= n }"
              :fill="(props.review.score ?? 0) >= n ? 'currentColor' : 'none'"
            />
          </div>
          <span class="frb-stat-num" :class="{ 'frb-stat-dim': props.review.score == null }">
            {{ scoreDisplay }}
          </span>
        </div>
        <div class="frb-stat-pill">
          <span class="frb-stat-label">批注</span>
          <span class="frb-stat-count">{{ totalTopLevelComments }}</span>
        </div>
      </div>

      <!-- 关联脚本分镜时间轴(仅成片审核且 finals 挂了 scriptId 时渲染) -->
      <ScriptShotTimeline
        v-if="props.review.scriptId != null && scriptShots.length > 0"
        class="frb-script-panel"
        :shots="scriptShots"
        :current-time="currentTime"
        :script-title="props.review.scriptTitle"
        :script-detail="scriptDetail"
        @seek="seekTo"
      />

      <!-- 主卡:批注流 + 底部 verdict -->
      <div class="frb-card frb-main-card">
        <!-- 批注流 -->
        <div class="frb-anno-list">
          <div v-if="timedComments.length === 0 && generalComments.length === 0" class="frb-empty">
            <MessageSquarePlus :size="22" :stroke-width="1.5" />
            <span>暂无批注</span>
            <span v-if="canComment" class="frb-empty-hint">暂停视频后点击「添加批注」</span>
          </div>

          <!-- 时间点批注 -->
          <article
            v-for="c in timedComments"
            :key="c.id"
            class="frb-anno-row"
            :class="{ 'is-resolved': c.resolved }"
          >
            <div class="frb-anno-title">
              <button
                class="frb-ts-chip"
                type="button"
                :title="`跳转到 ${fmtTime(c.timestampSeconds!)}`"
                @click="seekTo(c.timestampSeconds!)"
              >[{{ fmtTime(c.timestampSeconds!) }}]</button>
              <span class="frb-anno-author">{{ c.authorName }}</span>
              <button
                v-if="!c.resolved && canVerdict"
                class="frb-resolve-btn"
                type="button"
                title="标记为已解决"
                :disabled="resolveMutation.isPending.value"
                @click="resolveMutation.mutate(c.id)"
              >
                <Check :size="11" :stroke-width="2" />
              </button>
              <span v-else-if="c.resolved" class="frb-resolved-tag">已解决</span>
              <button
                v-if="canComment && c.authorId === myId && !c.resolved"
                class="frb-delete-btn"
                type="button"
                title="删除批注"
                :disabled="deleteMutation.isPending.value"
                @click="deleteMutation.mutate(c.id)"
              >
                <Trash2 :size="11" :stroke-width="1.75" />
              </button>
            </div>
            <p class="frb-anno-body">
              <component
                :is="c.severity === 'positive' ? CheckCircle2 : c.severity === 'critical' ? XCircle : null"
                v-if="c.severity !== 'suggestion'"
                :size="12"
                :stroke-width="1.75"
                class="frb-sev-icon"
                :class="`frb-sev-${c.severity}`"
              />{{ c.content }}
            </p>
            <div v-if="(replies.get(c.id) ?? []).length > 0" class="frb-reply-list">
              <div v-for="r in replies.get(c.id)" :key="r.id" class="frb-reply-item">
                <CornerDownRight :size="11" :stroke-width="1.5" class="frb-reply-icon" />
                <span class="frb-reply-author">{{ r.authorName }}：</span>
                <span class="frb-reply-body">{{ r.content }}</span>
              </div>
            </div>
          </article>

          <!-- 总体批注段 -->
          <template v-if="generalComments.length > 0">
            <div class="frb-section-divider">总体批注</div>
            <article
              v-for="c in generalComments"
              :key="c.id"
              class="frb-anno-row"
              :class="{ 'is-resolved': c.resolved }"
            >
              <div class="frb-anno-title">
                <span class="frb-anno-author frb-anno-author-only">{{ c.authorName }}</span>
                <span class="frb-anno-time">{{ fmtDate(c.createdAt) }}</span>
                <button
                  v-if="!c.resolved && canVerdict"
                  class="frb-resolve-btn"
                  type="button"
                  title="标记为已解决"
                  :disabled="resolveMutation.isPending.value"
                  @click="resolveMutation.mutate(c.id)"
                >
                  <Check :size="11" :stroke-width="2" />
                </button>
                <span v-else-if="c.resolved" class="frb-resolved-tag">已解决</span>
                <button
                  v-if="canComment && c.authorId === myId && !c.resolved"
                  class="frb-delete-btn"
                  type="button"
                  title="删除批注"
                  :disabled="deleteMutation.isPending.value"
                  @click="deleteMutation.mutate(c.id)"
                >
                  <Trash2 :size="11" :stroke-width="1.75" />
                </button>
              </div>
              <p class="frb-anno-body">
                <component
                  :is="c.severity === 'positive' ? CheckCircle2 : c.severity === 'critical' ? XCircle : null"
                  v-if="c.severity !== 'suggestion'"
                  :size="12"
                  :stroke-width="1.75"
                  class="frb-sev-icon"
                  :class="`frb-sev-${c.severity}`"
                />{{ c.content }}
              </p>
            </article>
          </template>
        </div>

        <!-- 已出结论(只读态) -->
        <div v-if="review.verdict && !canVerdict" class="frb-verdict-result">
          <div :class="['frb-vr-label', 'frb-vr-' + review.verdict]">
            {{ VERDICT_LABELS[review.verdict] }}
          </div>
          <div v-if="review.summary" class="frb-vr-summary">{{ review.summary }}</div>
        </div>
      </div>

      <!-- 底部 verdict 双按钮(移出主卡,贴底显示) -->
      <div
        v-if="canVerdict && !hideVerdictActions"
        class="frb-verdict-bar"
      >
        <button
          class="frb-vbtn frb-vbtn-reject"
          type="button"
          @click="emit('open-verdict', 'rejected')"
        >
          <XCircle :size="16" :stroke-width="1.75" />
          驳回
        </button>
        <button
          class="frb-vbtn frb-vbtn-approve"
          type="button"
          @click="emit('open-verdict', 'approved')"
        >
          <CheckCircle2 :size="16" :stroke-width="1.75" />
          通过
        </button>
      </div>
    </aside>
  </div>
</template>

<style scoped>
/* ===========================================
 * 总布局 · 大量留白
 * =========================================== */
.frb {
  display: grid;
  /* 右栏弹性宽度:窄屏自动收缩,宽屏不超过 440,确保左栏永远有足够空间居中视频 */
  grid-template-columns: minmax(0, 1fr) clamp(280px, 28%, 440px);
  gap: var(--s-8, 40px);
  padding: var(--s-6) var(--s-7, var(--s-6));
  /* 关键:占满父容器宽度,否则父级 flex 会把 grid 收缩到内容尺寸 */
  width: 100%;
  height: 100%;
  min-height: 0;
  background: var(--c-bg);
  box-sizing: border-box;
}

/* ===========================================
 * 左栏:视频舞台 + 时间轴
 * =========================================== */
.frb-left {
  display: flex;
  flex-direction: column;
  gap: var(--s-5);
  min-width: 0;
  min-height: 0;
}

.frb-stage {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 0;
  width: 100%;
}

.frb-video-wrap {
  position: relative;
  background: #0a0a0a;
  border-radius: var(--r-lg);
  overflow: hidden;
  aspect-ratio: 9 / 16;
  height: min(72vh, 680px);
  max-height: min(72vh, 680px);
  max-width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 12px 40px rgba(0, 0, 0, 0.14), 0 4px 12px rgba(0, 0, 0, 0.06);
}

.frb-video {
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
}

.frb-video-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  color: rgba(255, 255, 255, 0.55);
  font-size: var(--fs-13);
}
.frb-spin { animation: frb-spin 0.8s linear infinite; }
@keyframes frb-spin { to { transform: rotate(360deg); } }

/* 视频底部控制条 */
.frb-controls {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  display: flex;
  align-items: center;
  gap: var(--s-3);
  padding: var(--s-2) var(--s-3) var(--s-3);
  background: linear-gradient(to top, rgba(0, 0, 0, 0.7) 0%, rgba(0, 0, 0, 0) 100%);
  color: #fff;
  pointer-events: none;
}
.frb-controls > * { pointer-events: auto; }
.frb-play-btn {
  width: 30px;
  height: 30px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: none;
  background: rgba(255, 255, 255, 0.16);
  backdrop-filter: blur(8px);
  border-radius: 999px;
  color: #fff;
  cursor: pointer;
  transition: background 0.14s, transform 0.14s;
}
.frb-play-btn:hover { background: rgba(255, 255, 255, 0.28); transform: scale(1.05); }
.frb-time-display {
  flex: 1;
  font-size: var(--fs-12);
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.02em;
  font-weight: 500;
}
.frb-speed {
  font-size: var(--fs-11);
  font-weight: 600;
  padding: 3px 8px;
  background: rgba(255, 255, 255, 0.14);
  backdrop-filter: blur(8px);
  border-radius: var(--r-sm);
}

/* ===========================================
 * 时间轴
 * =========================================== */
.frb-timeline-wrap {
  display: flex;
  align-items: center;
  gap: var(--s-3);
}
.frb-timeline {
  position: relative;
  flex: 1;
  height: 44px;
  background: var(--c-surface-2);
  border-radius: var(--r-md);
  cursor: pointer;
}
.frb-timeline-cursor {
  position: absolute;
  top: 6px;
  bottom: 6px;
  width: 2px;
  margin-left: -1px;
  background: var(--c-primary);
  border-radius: 1px;
  opacity: 0.45;
  pointer-events: none;
  transition: left 0.12s linear;
}
.frb-marker {
  position: absolute;
  top: 8px;
  bottom: 8px;
  width: 6px;
  margin-left: -3px;
  border: none;
  border-radius: 3px;
  cursor: pointer;
  padding: 0;
  transition: transform 0.14s, width 0.14s, margin-left 0.14s;
}
.frb-marker:hover { transform: scaleY(1.06); width: 8px; margin-left: -4px; }
.frb-marker.sev-critical   { background: var(--c-danger); }
.frb-marker.sev-suggestion { background: var(--c-warning); }
.frb-marker.sev-positive   { background: var(--c-success); }

/* ===========================================
 * 右栏 · 卡片系统
 * =========================================== */
.frb-right {
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
  min-height: 0;
}

/* 通用卡片 · 对齐 Linear / Notion 极简风 */
.frb-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.03);
}

/* 顶部统计卡 · 横向两个 pill */
.frb-stat-card {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  padding: var(--s-4) var(--s-5);
}
.frb-stat-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}
.frb-stat-pill + .frb-stat-pill {
  padding-left: var(--s-3);
  border-left: 1px solid var(--c-border);
}
.frb-stat-label {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  margin-right: 4px;
}
.frb-stat-stars {
  display: inline-flex;
  align-items: center;
  gap: 1px;
}
.frb-rate-star {
  color: var(--c-border-2, #d2d2d7);
}
.frb-rate-on {
  color: var(--c-warning);
}
.frb-stat-num {
  font-size: var(--fs-13);
  font-weight: 700;
  color: var(--c-warning);
  font-variant-numeric: tabular-nums;
  margin-left: 4px;
}
.frb-stat-dim {
  color: var(--c-text-3);
}
.frb-stat-count {
  font-size: var(--fs-15);
  font-weight: 700;
  color: var(--c-text);
  font-variant-numeric: tabular-nums;
}

/* 主卡:占满剩余高度,内部 flex 列 */
.frb-main-card {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}

/* 关联脚本面板 · 位于 stat-card 与 main-card 之间,自己管理内部滚动 */
.frb-script-panel {
  flex-shrink: 0;
}

/* ===========================================
 * 批注流
 * =========================================== */
.frb-anno-list {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}

.frb-anno-row {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: var(--s-4) var(--s-5);
  border-bottom: 1px solid var(--c-border);
  transition: background 0.14s;
}
.frb-anno-row:last-child { border-bottom: none; }

.frb-anno-title {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  min-width: 0;
}

.frb-ts-chip {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-primary);
  background: transparent;
  border: none;
  padding: 0;
  cursor: pointer;
  font-variant-numeric: tabular-nums;
  flex-shrink: 0;
  letter-spacing: 0.01em;
}
.frb-ts-chip:hover { text-decoration: underline; text-underline-offset: 3px; }

.frb-anno-author {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-primary);
  flex-shrink: 0;
}
.frb-anno-author-only {
  flex: 1;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.frb-anno-time {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  margin-left: auto;
  flex-shrink: 0;
  font-variant-numeric: tabular-nums;
}

.frb-resolved-tag {
  margin-left: auto;
  font-size: var(--fs-11);
  color: var(--c-success);
  flex-shrink: 0;
}

.frb-resolve-btn {
  margin-left: auto;
  width: 22px;
  height: 22px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--c-border);
  background: var(--c-surface);
  color: var(--c-text-3);
  border-radius: var(--r-sm);
  cursor: pointer;
  flex-shrink: 0;
  transition: color 0.14s, border-color 0.14s, background 0.14s;
  opacity: 0;
}
.frb-anno-row:hover .frb-resolve-btn { opacity: 1; }
.frb-resolve-btn:hover:not(:disabled) {
  color: var(--c-success);
  border-color: var(--c-success);
  background: var(--c-success-bg);
}
.frb-resolve-btn:disabled { opacity: 0.45; cursor: not-allowed; }

.frb-anno-body {
  margin: 0;
  font-size: var(--fs-13);
  color: var(--c-text-2);
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
  display: flex;
  align-items: flex-start;
  gap: 6px;
}
.frb-sev-icon {
  flex-shrink: 0;
  margin-top: 3px;
}
.frb-sev-positive { color: var(--c-success); }
.frb-sev-critical { color: var(--c-danger); }
.frb-anno-body :deep(.frb-sev-positive) { color: var(--c-success); }

/* 已解决态 */
.is-resolved { opacity: 0.55; }
.is-resolved .frb-ts-chip { text-decoration: line-through; }

/* 回复 */
.frb-reply-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding-left: var(--s-3);
  border-left: 2px solid var(--c-border);
  margin-top: 4px;
}
.frb-reply-item {
  display: flex;
  align-items: flex-start;
  gap: 4px;
  font-size: var(--fs-12);
  color: var(--c-text-3);
  line-height: 1.55;
}
.frb-reply-icon { flex-shrink: 0; margin-top: 2px; }
.frb-reply-author { color: var(--c-text-2); font-weight: 500; }

.frb-section-divider {
  padding: var(--s-3) var(--s-5) var(--s-2);
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-text-3);
  background: transparent;
  text-transform: uppercase;
  letter-spacing: 0.06em;
  border-top: 1px solid var(--c-border);
}

.frb-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  padding: var(--s-10, var(--s-8)) var(--s-4);
  color: var(--c-text-3);
  font-size: var(--fs-13);
}
.frb-empty-hint { font-size: var(--fs-11); color: var(--c-text-3); }

/* ===========================================
 * 已出结论(只读态)
 * =========================================== */
.frb-verdict-result {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: var(--s-4) var(--s-5);
  border-top: 1px solid var(--c-border);
}
.frb-vr-label {
  font-size: var(--fs-13);
  font-weight: 600;
}
.frb-vr-approved    { color: var(--c-success); }
.frb-vr-conditional { color: var(--c-warning); }
.frb-vr-rejected    { color: var(--c-danger);  }
.frb-vr-summary {
  font-size: var(--fs-12);
  color: var(--c-text-2);
  line-height: 1.55;
  white-space: pre-wrap;
}

/* ===========================================
 * 底部 verdict 双按钮(贴底,主卡之外)
 * =========================================== */
.frb-verdict-bar {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--s-3);
  flex-shrink: 0;
}
.frb-vbtn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 14px var(--s-3);
  font-size: var(--fs-14);
  font-weight: 600;
  border-radius: var(--r-md);
  border: 1.5px solid transparent;
  cursor: pointer;
  transition: filter 0.14s, background 0.14s, border-color 0.14s, transform 0.14s;
}
.frb-vbtn:active { transform: scale(0.98); }
.frb-vbtn-reject {
  background: var(--c-surface);
  color: var(--c-danger);
  border-color: var(--c-danger);
}
.frb-vbtn-reject:hover { background: var(--c-danger-bg); }
.frb-vbtn-approve {
  background: var(--c-success);
  color: #fff;
  border-color: var(--c-success);
  box-shadow: 0 2px 8px rgba(47, 169, 90, 0.24);
}
.frb-vbtn-approve:hover { filter: brightness(1.06); box-shadow: 0 4px 12px rgba(47, 169, 90, 0.32); }

/* ===========================================
 * Inline 批注面板（时间轴下方）
 * =========================================== */
.frb-inline-panel {
  flex-shrink: 0;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  overflow: hidden;
}

/* 关闭态：按钮条 */
.frb-inline-panel:not(:has(.frb-panel-form)) {
  display: flex;
  align-items: center;
  padding: var(--s-2);
  gap: var(--s-2);
}

.frb-panel-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 14px;
  font-size: var(--fs-13);
  font-weight: 500;
  border-radius: var(--r-sm);
  cursor: pointer;
  border: none;
  font-family: inherit;
  transition: background 0.14s, color 0.14s;
}

.frb-panel-btn--primary {
  background: var(--c-primary);
  color: #fff;
}
.frb-panel-btn--primary:hover {
  background: color-mix(in srgb, var(--c-primary) 85%, #000);
}

.frb-panel-btn--soft {
  background: transparent;
  color: var(--c-text-2);
  border: 1px solid var(--c-border);
}
.frb-panel-btn--soft:hover {
  background: var(--c-surface-2);
  color: var(--c-text);
}

/* 展开态：表单 */
.frb-panel-form {
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
  padding: var(--s-4);
}

.frb-panel-form-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-2);
}

.frb-panel-ts {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: var(--fs-12);
  font-weight: 600;
  color: var(--c-primary);
  font-variant-numeric: tabular-nums;
}
.frb-panel-ts--general {
  color: var(--c-text-2);
}

.frb-panel-sev-tabs {
  display: inline-flex;
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  overflow: hidden;
}
.frb-panel-sev-tab {
  padding: 4px 10px;
  font-size: var(--fs-11);
  color: var(--c-text-2);
  background: transparent;
  border: none;
  border-right: 1px solid var(--c-border);
  cursor: pointer;
  font-family: inherit;
  transition: background 0.12s, color 0.12s;
}
.frb-panel-sev-tab:last-child { border-right: none; }
.frb-panel-sev-tab:hover { background: var(--c-surface-2); color: var(--c-text); }
.frb-panel-sev-on { background: var(--c-primary-bg); color: var(--c-primary); font-weight: 600; }

.frb-panel-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: var(--s-2);
}

.frb-panel-cancel {
  padding: 6px 14px;
  font-size: var(--fs-13);
  color: var(--c-text-2);
  background: transparent;
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  cursor: pointer;
  font-family: inherit;
  transition: background 0.14s;
}
.frb-panel-cancel:hover { background: var(--c-surface-2); }

.frb-panel-submit {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 14px;
  font-size: var(--fs-13);
  font-weight: 500;
  background: var(--c-primary);
  color: #fff;
  border: none;
  border-radius: var(--r-sm);
  cursor: pointer;
  font-family: inherit;
  transition: background 0.14s;
}
.frb-panel-submit:hover:not(:disabled) {
  background: color-mix(in srgb, var(--c-primary) 85%, #000);
}
.frb-panel-submit:disabled { opacity: 0.5; cursor: not-allowed; }
.frb-panel-spin { animation: frb-spin 0.8s linear infinite; }

.frb-delete-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  border: none;
  border-radius: var(--r-sm);
  background: transparent;
  color: var(--c-text-3);
  cursor: pointer;
  flex-shrink: 0;
  transition: background 0.14s, color 0.14s;
  opacity: 0;
}
.frb-anno-row:hover .frb-delete-btn { opacity: 1; }
.frb-delete-btn:hover {
  background: rgba(217, 59, 48, 0.08);
  color: var(--c-danger);
  opacity: 1;
}
.frb-delete-btn:disabled { opacity: 0.3; cursor: not-allowed; }
</style>
