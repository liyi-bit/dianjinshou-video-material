<script setup lang="ts">
/**
 * 审核详情页 · TASK-M2-008(脚本) + TASK-M2-009(成片)
 *
 * 契约:collab/api-contracts/review.http(stable 2026-04-11)
 * 设计系统参考:collab/design-system/DESIGN.md
 * 改造 9:脚本审核 = shot 定位批注 | 成片审核 = 时间戳批注
 *
 * 布局:
 *   顶部导航栏(← 返回 | 标题+编号 | 上/下一条)
 *   targetType='script':
 *     左栏(flex-1):只读分镜卡片 + 内联批注输入
 *     右栏(280px): 提交信息 + 批注统计 + 审核结果 + 操作按钮
 *   targetType='final':
 *     <FinalReviewBody>(含视频播放器 + 时间轴 + 批注列表 + 审核操作)
 *
 * 状态机:
 *   pending → [审核人点开] → in_review
 *   in_review → verdict(approved|conditional|rejected)
 *
 * UX-03:neighbors API prev/next 导航
 */
import { computed, ref, watch } from 'vue'
import FinalReviewBody from './FinalReviewBody.vue'
import { useRoute, useRouter } from 'vue-router'
import { useQuery, useMutation, useQueryClient } from '@tanstack/vue-query'
import {
  ArrowLeft,
  ChevronLeft,
  ChevronRight,
  MessageSquare,
  CheckCircle2,
  XCircle,
  AlertCircle,
  AlertTriangle,
  Loader2,
  Send,
  CornerDownRight,
  Check,
  ShieldAlert,
  ClipboardCheck,
  Star,
  Trash2,
} from 'lucide-vue-next'
import {
  getReview,
  startReview,
  addComment,
  resolveComment,
  deleteComment,
  submitVerdict,
  getNeighbors,
} from '@/api/review'
import { getScript } from '@/api/script'
import type { Shot } from '@/types/script'
import type {
  ReviewCommentDTO,
  CommentSeverity,
  ReviewVerdict,
} from '@/types/review'
import { STATUS_LABELS, SEVERITY_LABELS, URGENCY_LABELS, VERDICT_LABELS } from '@/types/review'
import { useAuthStore } from '@/stores/auth'
import { AppTextarea } from '@/components/primitives'
import { useRole } from '@/composables/useRole'
import { useToast } from '@/composables/useToast'
import type { BackendError } from '@/api/http'

const route  = useRoute()
const router = useRouter()
const auth   = useAuthStore()
const qc     = useQueryClient()
const toast  = useToast()

const reviewNumericId = computed(() => Number(route.params.id))
const myId = computed(() => auth.user?.id ?? null)

// ===== 详情查询 =====
const { data: reviewData, isLoading, isError, error: reviewError, refetch } = useQuery({
  queryKey: computed(() => ['review-detail', reviewNumericId.value]),
  queryFn:  () => getReview(reviewNumericId.value).then((r) => r.data.data),
  staleTime: 10_000,
  retry: (count, err) => {
    const code = (err as BackendError).code
    if (code === 401002 || code === 403001 || code === 403003 || code === 404006) return false
    return count < 1
  },
})

const detailErrorText = computed(() => {
  const code = (reviewError.value as BackendError | null)?.code
  if (code === 403001) return '无权限查看此审核'
  if (code === 403003) return '工作区未初始化，请联系管理员'
  if (code === 404006) return '审核不存在或已被删除'
  return '加载失败，请刷新重试'
})

const review = computed(() => reviewData.value ?? null)

// ===== 脚本内容（脚本审核才拉） =====
// 改造 9 · 原型 P07:左栏需要展示 shots,后端 ReviewDetailDTO 不带 shots,
// 这里用 review.targetId 单独拉一次脚本详情。版本差异以横幅提示,不阻止预览。
const { data: scriptData, isLoading: scriptLoading } = useQuery({
  queryKey: computed(() => ['review-script', review.value?.targetId, review.value?.targetType]),
  queryFn:  () => getScript(review.value!.targetId).then((r) => r.data.data),
  enabled:  computed(() => review.value?.targetType === 'script' && review.value.targetId != null),
  staleTime: 30_000,
})

const scriptShots = computed<Shot[]>(() => scriptData.value?.shots ?? [])
const scriptCurrentVersion = computed(() => scriptData.value?.currentVersion ?? null)
const isVersionStale = computed(() =>
  !!review.value?.targetVersion &&
  !!scriptCurrentVersion.value &&
  review.value.targetVersion !== scriptCurrentVersion.value,
)

// ===== neighbors =====
const { data: neighborsData } = useQuery({
  queryKey: computed(() => ['review-neighbors', reviewNumericId.value]),
  queryFn:  () => getNeighbors(reviewNumericId.value).then((r) => r.data.data),
  staleTime: 30_000,
})
const prevId = computed(() => neighborsData.value?.prev?.id ?? null)
const nextId = computed(() => neighborsData.value?.next?.id ?? null)

function goNeighbor(id: number) { router.replace(`/review/${id}`) }

// ===== 开始审核(pending → in_review) =====
const startMutation = useMutation({
  mutationFn: () => startReview(reviewNumericId.value),
  onSuccess:  () => refetch(),
})

// 进入详情时,若是 pending 且当前用户是 reviewer → 自动 start
watch(review, (r) => {
  if (r && r.status === 'pending' && r.reviewerId === myId.value) {
    startMutation.mutate()
  }
}, { immediate: true })

// ===== 批注 =====
// 按 shotIndex 分组,null 归属"总体批注"
const commentsByShotIndex = computed(() => {
  const map = new Map<number | null, ReviewCommentDTO[]>()
  for (const c of (review.value?.comments ?? [])) {
    if (c.parentCommentId != null) continue // 回复独立处理
    const key = c.shotIndex ?? null
    if (!map.has(key)) map.set(key, [])
    map.get(key)!.push(c)
  }
  return map
})

// 回复索引(commentId → 子批注列表)
const replies = computed(() => {
  const map = new Map<number, ReviewCommentDTO[]>()
  for (const c of (review.value?.comments ?? [])) {
    if (c.parentCommentId == null) continue
    if (!map.has(c.parentCommentId)) map.set(c.parentCommentId, [])
    map.get(c.parentCommentId)!.push(c)
  }
  return map
})

// ===== 内联批注表单（单一展开态）=====
interface InlineFormState {
  shotIndex: number | null   // null = 总体批注
  replyTo:   number | null   // 非 null 代表回复某条批注
  text:      string
  severity:  CommentSeverity
}

const inlineForm = ref<InlineFormState | null>(null)

function openInline(shotIndex: number | null, replyTo: number | null = null) {
  // 同一个触发点再次点击 → 折叠
  if (
    inlineForm.value &&
    inlineForm.value.shotIndex === shotIndex &&
    inlineForm.value.replyTo === replyTo
  ) {
    inlineForm.value = null
    return
  }
  inlineForm.value = { shotIndex, replyTo, text: '', severity: 'suggestion' }
}

function closeInline() {
  inlineForm.value = null
}

const addCommentMutation = useMutation({
  mutationFn: () => {
    const f = inlineForm.value!
    return addComment(reviewNumericId.value, {
      content:  f.text.trim(),
      severity: f.severity,
      ...(f.shotIndex != null ? { shotIndex: f.shotIndex } : {}),
      ...(f.replyTo   != null ? { parentCommentId: f.replyTo } : {}),
    })
  },
  onSuccess: () => {
    closeInline()
    refetch()
    qc.invalidateQueries({ queryKey: ['reviews'] })
  },
})

function submitComment() {
  if (!inlineForm.value?.text.trim()) return
  addCommentMutation.mutate()
}

// 解决批注
const resolveMutation = useMutation({
  mutationFn: (commentId: number) => resolveComment(reviewNumericId.value, commentId),
  onSuccess:  () => { refetch(); qc.invalidateQueries({ queryKey: ['reviews'] }) },
})

// 删除批注
const deleteCommentMutation = useMutation({
  mutationFn: (commentId: number) => deleteComment(commentId),
  onSuccess: () => { refetch(); qc.invalidateQueries({ queryKey: ['reviews'] }) },
})

// ===== 审核结果 =====
const verdictOpen    = ref(false)
const verdictChoice  = ref<ReviewVerdict>('approved')
const verdictSummary = ref('')
const verdictScore   = ref<number>(0)   // V29 · 仅成片审核使用
const verdictLoading = ref(false)
const verdictError   = ref('')

function openVerdict(v: ReviewVerdict) {
  verdictChoice.value  = v
  verdictSummary.value = ''
  verdictScore.value   = review.value?.score ?? 0
  verdictError.value   = ''
  verdictOpen.value    = true
}

async function confirmVerdict() {
  verdictLoading.value = true
  verdictError.value   = ''
  try {
    // 若仍为 pending,先 start 让 status → in_review,后端 verdict 才不会拒
    if (review.value?.status === 'pending') {
      try {
        await startReview(reviewNumericId.value)
      } catch {
        // 已被他人 start / 已不在 pending 都忽略,直接尝试 verdict
      }
    }
    const isFinal = review.value?.targetType === 'final'
    await submitVerdict(reviewNumericId.value, {
      verdict: verdictChoice.value,
      summary: verdictSummary.value || undefined,
      ...(isFinal && verdictScore.value > 0 ? { score: verdictScore.value } : {}),
    })
    verdictOpen.value = false
    refetch()
    qc.invalidateQueries({ queryKey: ['reviews'] })
  } catch (e: unknown) {
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    verdictError.value = msg ?? '提交失败，请稍后重试'
    toast.error('审核结果提交失败', verdictError.value)
  } finally {
    verdictLoading.value = false
  }
}

// ===== 权限计算 =====
const { canReview: roleCanReview } = useRole()
const isReviewer = computed(
  () => review.value?.reviewerId === myId.value || review.value?.reviewerId == null,
)
// 审核页面入口:未出 verdict + 用户是 reviewer/admin/无人指派 → 允许审核
// (放宽 in_review 限制,pending 也允许;首次 verdict 时后端若 pending 会自动 start)
const canVerdict = computed(() => {
  const r = review.value
  if (!r) return false
  if (r.verdict) return false
  return isReviewer.value && (r.status === 'in_review' || r.status === 'pending')
})
const canComment = computed(
  () => review.value?.status === 'in_review' || review.value?.status === 'pending',
)

/** 从成品列表「查看审核」入口进来 → 只读模式，不显示任何操作按钮 */
const viewOnly = computed(() => route.query.from === 'finals')

const effectiveCanComment = computed(() => !viewOnly.value && canComment.value && roleCanReview.value)
const effectiveCanVerdict = computed(() => !viewOnly.value && canVerdict.value && roleCanReview.value)

// ===== 工具 =====
function statusClass(s: string) {
  const m: Record<string, string> = {
    approved: 'sc-approved', conditional: 'sc-conditional',
    rejected: 'sc-rejected', in_review: 'sc-in-review', pending: 'sc-pending',
  }
  return m[s] ?? 'sc-pending'
}

function severityClass(s: CommentSeverity) {
  return s === 'critical' ? 'sev-critical' : s === 'positive' ? 'sev-positive' : 'sev-suggestion'
}

function severityIcon(s: CommentSeverity) {
  return s === 'critical' ? XCircle : s === 'positive' ? CheckCircle2 : AlertCircle
}

function fmtDate(iso: string) {
  return new Date(iso).toLocaleString('zh-CN', {
    month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit',
  })
}

function progressPct(r: typeof reviewData.value) {
  if (!r || r.totalComments === 0) return 0
  return Math.round((r.resolvedComments / r.totalComments) * 100)
}

// 批注严重度统计(对齐原型 P07 右栏)
const severityStats = computed(() => {
  const list = review.value?.comments ?? []
  let critical = 0, suggestion = 0, positive = 0
  for (const c of list) {
    if (c.parentCommentId != null) continue
    if (c.severity === 'critical') critical++
    else if (c.severity === 'positive') positive++
    else suggestion++
  }
  return { critical, suggestion, positive }
})

/** shot.index 是分镜业务序号(从 1 开始),用于批注 shotIndex 关联 */
function si(shot: Shot, idx: number): number {
  return typeof shot.index === 'number' ? shot.index : idx + 1
}

/** V43 · 按 shotIndex 取预览帧 URL（映射 key 为字符串） */
function previewFor(shot: Shot, idx: number): string | null {
  const map = scriptData.value?.shotPreviews
  if (!map) return null
  return map[String(si(shot, idx))] ?? null
}

/** 从 "v2.0" 这类版本字符串中提取迭代次数，v2.0 → 2 */
function parseIteration(ver: string | null): number {
  if (!ver) return 1
  const m = ver.match(/v?(\d+)/)
  return m ? parseInt(m[1]) : 1
}

/** 提交人/审核人名字取首字（最多2字）用于头像 */
function nameInitial(name: string | null): string {
  if (!name) return '?'
  return name.slice(0, 2)
}

/** 有批注的分镜数量 */
const shotsWithCommentCount = computed(() =>
  scriptShots.value.filter(
    (shot, idx) => (commentsByShotIndex.value.get(si(shot, idx)) ?? []).length > 0,
  ).length,
)

/** 无批注的分镜数量 */
const unannotatedCount = computed(() =>
  Math.max(0, scriptShots.value.length - shotsWithCommentCount.value),
)

/** 批注快览列表（排除 reply，按 shotIndex 升序，null 放最前） */
const allTopComments = computed(() => {
  return (review.value?.comments ?? [])
    .filter((c) => c.parentCommentId == null)
    .sort((a, b) => {
      const ai = a.shotIndex ?? -1
      const bi = b.shotIndex ?? -1
      return ai - bi
    })
})

/** 审核历史折叠状态 */
const historyOpen = ref(false)

/** 批注列表快览展开状态 */
const commentListExpanded = ref(false)

/** 分镜卡片 ref map，用于滚动定位 */
const shotRefs = ref<Record<number, HTMLElement | null>>({})
function setShotRef(el: HTMLElement | null, shotIndex: number) {
  shotRefs.value[shotIndex] = el
}
function scrollToShot(shotIndex: number | null) {
  if (shotIndex == null) return
  const el = shotRefs.value[shotIndex]
  el?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}
</script>

<template>
  <div class="rd-page">
    <!-- 顶部导航 -->
    <div class="rd-topbar">
      <button class="topbar-back" @click="router.back()">
        <ArrowLeft :size="16" :stroke-width="1.5" />
        <span>返回</span>
      </button>

      <div class="topbar-center" v-if="review">
        <span class="topbar-title">{{ review.targetTitle }}</span>
        <span class="topbar-id">{{ review.reviewId }}</span>
        <span class="status-chip" :class="statusClass(review.status)">
          {{ STATUS_LABELS[review.status] }}
        </span>
      </div>
      <div class="topbar-center" v-else>
        <span class="topbar-title">审核详情</span>
      </div>

      <!-- 上/下一条 -->
      <div class="topbar-nav">
        <button
          class="nav-btn"
          :disabled="prevId == null"
          @click="prevId && goNeighbor(prevId)"
          title="上一条"
        >
          <ChevronLeft :size="16" :stroke-width="1.5" />
        </button>
        <button
          class="nav-btn"
          :disabled="nextId == null"
          @click="nextId && goNeighbor(nextId)"
          title="下一条"
        >
          <ChevronRight :size="16" :stroke-width="1.5" />
        </button>
      </div>
    </div>

    <!-- loading / error -->
    <div v-if="isLoading" class="rd-state">
      <Loader2 :size="28" :stroke-width="1.5" class="spin" />
      <span>加载中…</span>
    </div>
    <div v-else-if="isError" class="rd-state">
      <ShieldAlert :size="28" :stroke-width="1.5" style="color:var(--c-danger)" />
      <span>{{ detailErrorText }}</span>
    </div>

    <!-- 主体 · 成片审核(FinalReviewBody 自包含左右栏) -->
    <div v-else-if="review && review.targetType === 'final'" class="rd-main-wrap">
      <!-- 上次退回原因横幅 -->
      <div v-if="review.lastRejectReason" class="rd-reject-banner">
        <AlertTriangle :size="16" :stroke-width="1.75" class="rd-reject-icon" />
        <div class="rd-reject-main">
          <div class="rd-reject-title">
            上次退回原因
            <span v-if="review.lastRejectVersion" class="rd-reject-meta">·{{ review.lastRejectVersion }}</span>
            <span v-if="review.lastRejectReviewer" class="rd-reject-meta">·{{ review.lastRejectReviewer }}</span>
            <span v-if="review.lastRejectAt" class="rd-reject-meta">·{{ fmtDate(review.lastRejectAt) }}</span>
          </div>
          <div class="rd-reject-body">{{ review.lastRejectReason }}</div>
        </div>
      </div>
      <div class="rd-main rd-main-final">
        <FinalReviewBody
          :review="review"
          :review-id="reviewNumericId"
          :can-comment="effectiveCanComment"
          :can-verdict="effectiveCanVerdict"
          :my-id="myId"
          @open-verdict="openVerdict"
          @refetch="refetch"
        />
      </div>
    </div>

    <!-- 主体 · 脚本审核 -->
    <div v-else-if="review" class="rd-main-wrap">
      <!-- 上次退回原因横幅 -->
      <div v-if="review.lastRejectReason" class="rd-reject-banner">
        <AlertTriangle :size="16" :stroke-width="1.75" class="rd-reject-icon" />
        <div class="rd-reject-main">
          <div class="rd-reject-title">
            上次退回原因
            <span v-if="review.lastRejectVersion" class="rd-reject-meta">·{{ review.lastRejectVersion }}</span>
            <span v-if="review.lastRejectReviewer" class="rd-reject-meta">·{{ review.lastRejectReviewer }}</span>
            <span v-if="review.lastRejectAt" class="rd-reject-meta">·{{ fmtDate(review.lastRejectAt) }}</span>
          </div>
          <div class="rd-reject-body">{{ review.lastRejectReason }}</div>
        </div>
      </div>
      <div class="rd-main">
      <!-- ===== 左栏:脚本分镜 + 批注 ===== -->
      <div class="rd-left">
        <!-- 总体批注区 -->
        <div class="section-block">
          <div class="section-label-row">
            <span class="section-label">总体批注</span>
            <button
              v-if="effectiveCanComment"
              class="shot-add-btn"
              :class="{ 'shot-add-btn--active': inlineForm && inlineForm.shotIndex === null && inlineForm.replyTo === null }"
              @click="openInline(null)"
            >
              <MessageSquare :size="12" :stroke-width="1.5" />
              添加批注
            </button>
          </div>
          <div v-if="(commentsByShotIndex.get(null) ?? []).length > 0" class="comment-list">
            <div
              v-for="c in commentsByShotIndex.get(null)"
              :key="c.id"
              class="comment-item"
              :class="severityClass(c.severity)"
            >
              <div class="comment-head">
                <component :is="severityIcon(c.severity)" :size="13" :stroke-width="1.5" class="sev-icon" />
                <span class="comment-author">{{ c.authorName }}</span>
                <span class="sev-badge" :class="'sev-badge--' + c.severity">{{ SEVERITY_LABELS[c.severity] }}</span>
                <span class="comment-time">{{ fmtDate(c.createdAt) }}</span>
                <span v-if="c.resolved" class="resolved-tag">已解决</span>
                <button
                  v-else-if="effectiveCanVerdict"
                  class="resolve-btn"
                  @click="resolveMutation.mutate(c.id)"
                  :disabled="resolveMutation.isPending.value"
                >
                  <Check :size="12" :stroke-width="2" />
                  解决
                </button>
                <button
                  v-if="effectiveCanComment && c.authorId === myId && !c.resolved"
                  class="anno-delete-btn"
                  type="button"
                  title="删除批注"
                  :disabled="deleteCommentMutation.isPending.value"
                  @click.stop="deleteCommentMutation.mutate(c.id)"
                >
                  <Trash2 :size="11" :stroke-width="1.75" />
                </button>
              </div>
              <p class="comment-body">{{ c.content }}</p>
              <div v-if="(replies.get(c.id) ?? []).length > 0" class="reply-list">
                <div v-for="r in replies.get(c.id)" :key="r.id" class="reply-item">
                  <CornerDownRight :size="12" :stroke-width="1.5" class="reply-icon" />
                  <span class="reply-author">{{ r.authorName }}：</span>
                  <span class="reply-body">{{ r.content }}</span>
                </div>
              </div>
              <div v-if="effectiveCanComment" class="reply-input-wrap">
                <button
                  class="reply-trigger"
                  :class="{ 'reply-trigger--active': inlineForm && inlineForm.replyTo === c.id }"
                  @click="openInline(null, c.id)"
                >
                  <CornerDownRight :size="12" :stroke-width="1.5" />
                  回复
                </button>
                <!-- 内联回复表单 -->
                <div
                  v-if="inlineForm && inlineForm.replyTo === c.id"
                  class="inline-comment-form inline-comment-form--reply"
                  @keydown.esc="closeInline"
                >
                  <AppTextarea
                    v-model="inlineForm.text"
                    placeholder="输入回复内容…"
                    :rows="2"
                    style="font-size:13px"
                    autofocus
                  />
                  <div class="inline-form-actions">
                    <button class="btn-cancel" @click="closeInline">取消</button>
                    <button
                      class="btn-submit"
                      :disabled="!inlineForm.text.trim() || addCommentMutation.isPending.value"
                      @click="submitComment"
                    >
                      <Loader2 v-if="addCommentMutation.isPending.value" :size="12" :stroke-width="1.5" class="spin" />
                      <Send v-else :size="12" :stroke-width="1.5" />
                      提交
                    </button>
                  </div>
                </div>
              </div>
            </div>
          </div>
          <!-- 总体批注区内联添加表单 -->
          <div
            v-if="inlineForm && inlineForm.shotIndex === null && inlineForm.replyTo === null"
            class="inline-comment-form inline-comment-form--section"
            @keydown.esc="closeInline"
          >
            <div class="severity-tabs">
              <button
                v-for="sv in (['suggestion','critical','positive'] as CommentSeverity[])"
                :key="sv"
                class="sev-tab"
                :class="{ 'sev-tab-on': inlineForm.severity === sv }"
                @click="inlineForm.severity = sv"
              >{{ SEVERITY_LABELS[sv] }}</button>
            </div>
            <AppTextarea
              v-model="inlineForm.text"
              placeholder="输入批注内容…"
              :rows="3"
              style="font-size:13px"
              autofocus
            />
            <div class="inline-form-actions">
              <button class="btn-cancel" @click="closeInline">取消</button>
              <button
                class="btn-submit"
                :disabled="!inlineForm.text.trim() || addCommentMutation.isPending.value"
                @click="submitComment"
              >
                <Loader2 v-if="addCommentMutation.isPending.value" :size="12" :stroke-width="1.5" class="spin" />
                <Send v-else :size="12" :stroke-width="1.5" />
                提交
              </button>
            </div>
          </div>
        </div>

        <!-- 版本不一致提示 -->
        <div v-if="isVersionStale" class="rd-version-banner">
          <AlertCircle :size="14" :stroke-width="1.75" />
          提交时版本 <strong>{{ review.targetVersion }}</strong>，当前脚本最新版本 <strong>{{ scriptCurrentVersion }}</strong>，预览的是最新内容
        </div>

        <!-- 脚本加载中 -->
        <div v-if="scriptLoading" class="no-shots">
          <Loader2 :size="22" :stroke-width="1.5" class="spin" />
          <span>加载脚本内容…</span>
        </div>

        <!-- 分镜卡片列表 -->
        <div
          v-for="(shot, idx) in scriptShots"
          :key="idx"
          class="shot-block"
          :ref="(el) => setShotRef(el as HTMLElement | null, si(shot, idx))"
        >
          <div class="shot-header">
            <div class="shot-header-left">
              <span class="shot-index">Shot {{ String(si(shot, idx)).padStart(2, '0') }}</span>
              <span v-if="shot.title" class="shot-title">· {{ shot.title }}</span>
              <span v-if="shot.timeRange" class="shot-time">({{ shot.timeRange }})</span>
            </div>
            <button
              v-if="effectiveCanComment"
              class="shot-add-btn"
              :class="{ 'shot-add-btn--active': inlineForm && inlineForm.shotIndex === si(shot, idx) && inlineForm.replyTo === null }"
              @click="openInline(si(shot, idx))"
            >
              <MessageSquare :size="12" :stroke-width="1.5" />
              添加批注
            </button>
          </div>

          <div class="shot-content">
            <a
              v-if="previewFor(shot, idx)"
              class="shot-preview"
              :href="previewFor(shot, idx)!"
              target="_blank"
              rel="noopener"
              title="点击查看原图"
            >
              <img :src="previewFor(shot, idx)!" alt="分镜预览帧" />
            </a>
            <div class="shot-field">
              <span class="field-label">画面</span>
              <p class="field-value">{{ shot.visual || '—' }}</p>
            </div>
            <div class="shot-field">
              <span class="field-label">口播</span>
              <p class="field-value">{{ shot.voiceover || '—' }}</p>
            </div>
            <div v-if="shot.notes" class="shot-field">
              <span class="field-label">备注</span>
              <p class="field-value field-value--muted">{{ shot.notes }}</p>
            </div>
            <div v-if="shot.params?.scene || shot.params?.camera || shot.params?.sfx" class="shot-params">
              <span v-if="shot.params?.scene"  class="param-tag">{{ shot.params.scene }}</span>
              <span v-if="shot.params?.camera" class="param-tag">{{ shot.params.camera }}</span>
              <span v-if="shot.params?.sfx"    class="param-tag param-tag--sfx">{{ shot.params.sfx }}</span>
            </div>
          </div>

          <!-- 这条分镜的批注 -->
          <div
            class="shot-comments"
            v-if="(commentsByShotIndex.get(si(shot, idx)) ?? []).length > 0"
          >
            <div
              v-for="c in (commentsByShotIndex.get(si(shot, idx)) ?? [])"
              :key="c.id"
              class="comment-item"
              :class="severityClass(c.severity)"
            >
              <div class="comment-head">
                <component :is="severityIcon(c.severity)" :size="13" :stroke-width="1.5" class="sev-icon" />
                <span class="comment-author">{{ c.authorName }}</span>
                <span class="sev-badge" :class="'sev-badge--' + c.severity">{{ SEVERITY_LABELS[c.severity] }}</span>
                <span class="comment-time">{{ fmtDate(c.createdAt) }}</span>
                <span v-if="c.resolved" class="resolved-tag">已解决</span>
                <button
                  v-else-if="effectiveCanVerdict"
                  class="resolve-btn"
                  @click="resolveMutation.mutate(c.id)"
                  :disabled="resolveMutation.isPending.value"
                >
                  <Check :size="12" :stroke-width="2" />
                  解决
                </button>
                <button
                  v-if="effectiveCanComment && c.authorId === myId && !c.resolved"
                  class="anno-delete-btn"
                  type="button"
                  title="删除批注"
                  :disabled="deleteCommentMutation.isPending.value"
                  @click.stop="deleteCommentMutation.mutate(c.id)"
                >
                  <Trash2 :size="11" :stroke-width="1.75" />
                </button>
              </div>
              <p class="comment-body">{{ c.content }}</p>
              <div v-if="(replies.get(c.id) ?? []).length > 0" class="reply-list">
                <div v-for="r in replies.get(c.id)" :key="r.id" class="reply-item">
                  <CornerDownRight :size="12" :stroke-width="1.5" class="reply-icon" />
                  <span class="reply-author">{{ r.authorName }}：</span>
                  <span class="reply-body">{{ r.content }}</span>
                </div>
              </div>
              <div v-if="effectiveCanComment" class="reply-input-wrap">
                <button
                  class="reply-trigger"
                  :class="{ 'reply-trigger--active': inlineForm && inlineForm.replyTo === c.id }"
                  @click="openInline(si(shot, idx), c.id)"
                >
                  <CornerDownRight :size="12" :stroke-width="1.5" />
                  回复
                </button>
                <!-- 内联回复表单 -->
                <div
                  v-if="inlineForm && inlineForm.replyTo === c.id"
                  class="inline-comment-form inline-comment-form--reply"
                  @keydown.esc="closeInline"
                >
                  <AppTextarea
                    v-model="inlineForm.text"
                    placeholder="输入回复内容…"
                    :rows="2"
                    style="font-size:13px"
                    autofocus
                  />
                  <div class="inline-form-actions">
                    <button class="btn-cancel" @click="closeInline">取消</button>
                    <button
                      class="btn-submit"
                      :disabled="!inlineForm.text.trim() || addCommentMutation.isPending.value"
                      @click="submitComment"
                    >
                      <Loader2 v-if="addCommentMutation.isPending.value" :size="12" :stroke-width="1.5" class="spin" />
                      <Send v-else :size="12" :stroke-width="1.5" />
                      提交
                    </button>
                  </div>
                </div>
              </div>
            </div>
          </div>
          <!-- 分镜内联添加批注表单 -->
          <div
            v-if="inlineForm && inlineForm.shotIndex === si(shot, idx) && inlineForm.replyTo === null"
            class="inline-comment-form"
            @keydown.esc="closeInline"
          >
            <div class="severity-tabs">
              <button
                v-for="sv in (['suggestion','critical','positive'] as CommentSeverity[])"
                :key="sv"
                class="sev-tab"
                :class="{ 'sev-tab-on': inlineForm.severity === sv }"
                @click="inlineForm.severity = sv"
              >{{ SEVERITY_LABELS[sv] }}</button>
            </div>
            <AppTextarea
              v-model="inlineForm.text"
              placeholder="输入批注内容…"
              :rows="3"
              style="font-size:13px"
              autofocus
            />
            <div class="inline-form-actions">
              <button class="btn-cancel" @click="closeInline">取消</button>
              <button
                class="btn-submit"
                :disabled="!inlineForm.text.trim() || addCommentMutation.isPending.value"
                @click="submitComment"
              >
                <Loader2 v-if="addCommentMutation.isPending.value" :size="12" :stroke-width="1.5" class="spin" />
                <Send v-else :size="12" :stroke-width="1.5" />
                提交
              </button>
            </div>
          </div>
        </div>

        <!-- 空态 -->
        <div v-if="!scriptLoading && scriptShots.length === 0" class="no-shots">
          <ClipboardCheck :size="28" :stroke-width="1.5" style="opacity:.3" />
          <span>该脚本暂无分镜内容</span>
        </div>

        <!-- 底部审核操作栏（sticky，审核人专属） -->
        <div v-if="effectiveCanVerdict" class="rd-verdict-bar">
          <button class="verdict-bar-btn vbar-reject" @click="openVerdict('rejected')">
            <XCircle :size="14" :stroke-width="1.5" />
            退回修改
          </button>
          <button class="verdict-bar-btn vbar-conditional" @click="openVerdict('conditional')">
            <AlertCircle :size="14" :stroke-width="1.5" />
            有条件通过
          </button>
          <button class="verdict-bar-btn vbar-approve" @click="openVerdict('approved')">
            <CheckCircle2 :size="14" :stroke-width="1.5" />
            通过
          </button>
        </div>
      </div>

      <!-- ===== 右栏:信息面板 ===== -->
      <div class="rd-right">
        <!-- 审核摘要 -->
        <div class="info-card">
          <div class="info-section-title">审核摘要</div>
          <!-- 提交人 -->
          <div class="summary-person-row">
            <div class="person-avatar">{{ nameInitial(review.submitterName) }}</div>
            <div class="person-meta">
              <span class="person-name">{{ review.submitterName }}</span>
              <span class="person-sub">{{ fmtDate(review.createdAt) }} 提交</span>
            </div>
          </div>
          <!-- 版本 -->
          <div class="info-row">
            <span class="info-label">版本</span>
            <span class="info-value info-value--mono">
              {{ review.targetVersion ?? '—' }}
              <span v-if="review.targetVersion" class="iter-badge">第 {{ parseIteration(review.targetVersion) }} 次提交</span>
            </span>
          </div>
          <!-- 紧急度 -->
          <div class="info-row">
            <span class="info-label">紧急度</span>
            <span class="urgency-badge" :class="'urgency-' + review.urgency">
              <span class="urgency-dot" />
              {{ URGENCY_LABELS[review.urgency] }}
            </span>
          </div>
          <!-- 审核人 -->
          <div class="summary-person-row" v-if="review.reviewerName">
            <div class="person-avatar person-avatar--reviewer">{{ nameInitial(review.reviewerName) }}</div>
            <div class="person-meta">
              <span class="person-name">{{ review.reviewerName }}</span>
              <span class="person-sub">审核人</span>
            </div>
          </div>
          <div v-if="review.note" class="info-note">{{ review.note }}</div>
        </div>

        <!-- 批注统计 -->
        <div class="info-card">
          <div class="info-section-title">批注统计</div>
          <div class="sev-stats">
            <div class="sev-stat sev-stat--critical">
              <span class="sev-num">{{ severityStats.critical }}</span>
              <span class="sev-name">严重</span>
            </div>
            <div class="sev-stat sev-stat--positive">
              <span class="sev-num">{{ severityStats.positive }}</span>
              <span class="sev-name">正面</span>
            </div>
            <div class="sev-stat sev-stat--unannotated">
              <span class="sev-num">{{ unannotatedCount }}</span>
              <span class="sev-name">未批注</span>
            </div>
          </div>
        </div>

        <!-- 批注列表快览 -->
        <div class="info-card" v-if="allTopComments.length > 0">
          <div class="info-section-title">批注列表</div>
          <div class="comment-quick-list">
            <button
              v-for="c in (commentListExpanded ? allTopComments : allTopComments.slice(0, 8))"
              :key="c.id"
              class="cql-item"
              @click="scrollToShot(c.shotIndex)"
            >
              <span class="cql-loc">
                {{ c.shotIndex != null ? `Shot ${String(c.shotIndex).padStart(2,'0')}` : '总体' }}
              </span>
              <span class="cql-sev" :class="'cql-sev--' + c.severity">{{ SEVERITY_LABELS[c.severity] }}</span>
              <span class="cql-preview">{{ c.content.slice(0, 28) }}{{ c.content.length > 28 ? '…' : '' }}</span>
            </button>
            <button
              v-if="allTopComments.length > 8"
              class="cql-expand-btn"
              @click="commentListExpanded = !commentListExpanded"
            >
              {{ commentListExpanded ? '收起 ▴' : `查看全部 ${allTopComments.length} 条 ▾` }}
            </button>
          </div>
        </div>

        <!-- 批注进度 -->
        <div class="info-card" v-if="review.totalComments > 0">
          <div class="info-section-title">批注进度</div>
          <div class="progress-bar-wrap">
            <div class="progress-bar">
              <div class="progress-fill" :style="{ width: progressPct(review) + '%' }" />
            </div>
            <span class="progress-label">
              {{ review.resolvedComments }} / {{ review.totalComments }} 已解决
              ({{ progressPct(review) }}%)
            </span>
          </div>
        </div>

        <!-- 审核结论（已出） -->
        <div v-if="review.verdict" class="info-card">
          <div class="info-section-title">审核结论</div>
          <div class="verdict-result" :class="'vr-' + review.verdict">
            {{ VERDICT_LABELS[review.verdict] }}
          </div>
          <div v-if="review.summary" class="verdict-summary">{{ review.summary }}</div>
          <div v-if="review.resolvedAt" class="info-row">
            <span class="info-label">完成于</span>
            <span class="info-value">{{ fmtDate(review.resolvedAt) }}</span>
          </div>
        </div>

        <!-- 审核历史 -->
        <div class="info-card">
          <button class="history-header" @click="historyOpen = !historyOpen">
            <span class="info-section-title" style="margin-bottom:0">审核历史</span>
            <ChevronRight
              :size="14"
              :stroke-width="1.5"
              class="history-chevron"
              :class="{ 'history-chevron--open': historyOpen }"
            />
          </button>
          <div v-if="historyOpen" class="history-list">
            <div v-if="review.lastRejectVersion" class="history-item history-item--rejected">
              <span class="history-ver">{{ review.lastRejectVersion }}</span>
              <span class="history-label">已退回</span>
              <span class="history-time" v-if="review.lastRejectAt">{{ fmtDate(review.lastRejectAt) }}</span>
            </div>
            <div class="history-item history-item--current">
              <span class="history-ver">{{ review.targetVersion ?? '当前' }}</span>
              <span class="history-label">当前</span>
              <span class="history-time">{{ fmtDate(review.createdAt) }}</span>
            </div>
          </div>
        </div>
      </div>
      </div>
    </div>

    <!-- ===== 审核结果确认浮层 ===== -->
    <Teleport to="body">
      <div v-if="verdictOpen" class="verdict-overlay" @click.self="verdictOpen = false">
        <div class="verdict-modal">
          <h3 class="vm-title">确认审核结论</h3>
          <div class="vm-verdict-label" :class="'vr-' + verdictChoice">
            {{ VERDICT_LABELS[verdictChoice] }}
          </div>

          <!-- 评分(仅成片审核) -->
          <div v-if="review?.targetType === 'final'" class="vm-rate-row">
            <span class="vm-label vm-label-inline">评分（可选）</span>
            <div class="vm-stars">
              <button
                v-for="n in 5"
                :key="n"
                type="button"
                class="vm-star"
                :class="{ 'vm-star-on': verdictScore >= n }"
                :title="`${n} 星`"
                @click="verdictScore = verdictScore === n ? 0 : n"
              >
                <Star :size="20" :stroke-width="1.5" :fill="verdictScore >= n ? 'currentColor' : 'none'" />
              </button>
              <span v-if="verdictScore > 0" class="vm-score-num">{{ verdictScore }}.0</span>
            </div>
          </div>

          <label class="vm-label">审核意见（可选）</label>
          <AppTextarea
            v-model="verdictSummary"
            placeholder="简述审核意见，提交者会收到通知…"
            :rows="4"
          />
          <p v-if="verdictError" class="vm-error">{{ verdictError }}</p>
          <div class="vm-actions">
            <button class="btn-cancel" @click="verdictOpen = false">取消</button>
            <button
              class="btn-confirm"
              :class="'btn-' + verdictChoice"
              :disabled="verdictLoading"
              @click="confirmVerdict"
            >
              <Loader2 v-if="verdictLoading" :size="13" :stroke-width="1.5" class="spin" />
              确认提交
            </button>
          </div>
        </div>
      </div>
    </Teleport>
  </div>
</template>

<style scoped>
.rd-page {
  display: flex;
  flex-direction: column;
  height: 100%;
  overflow: hidden;
  background: var(--c-bg);
}

/* ===== 顶部导航 ===== */
.rd-topbar {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  padding: 0 var(--s-4);
  height: 52px;
  border-bottom: 1px solid var(--c-border);
  background: var(--c-surface);
  flex-shrink: 0;
}

.topbar-back {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 13px;
  color: var(--c-text-2);
  background: none;
  border: none;
  cursor: pointer;
  padding: var(--s-1) var(--s-2);
  border-radius: var(--r-sm);
  transition: background 0.12s;
}
.topbar-back:hover { background: var(--c-surface-2); }

.topbar-center {
  flex: 1;
  display: flex;
  align-items: center;
  gap: var(--s-2);
  min-width: 0;
}
.topbar-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.topbar-id {
  font-size: 12px;
  color: var(--c-text-3);
  flex-shrink: 0;
}

.topbar-nav {
  display: flex;
  gap: var(--s-1);
  flex-shrink: 0;
}
.nav-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  background: none;
  color: var(--c-text-2);
  cursor: pointer;
  transition: background 0.12s;
}
.nav-btn:hover:not(:disabled) { background: var(--c-surface-2); }
.nav-btn:disabled { opacity: .35; cursor: not-allowed; }

/* 状态 chip */
.status-chip {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 100px;
  font-size: 11px;
  font-weight: 500;
  flex-shrink: 0;
}
.sc-pending    { background: rgba(142,142,147,.12); color: var(--c-text-3); }
.sc-in-review  { background: var(--c-primary-bg);  color: var(--c-primary); }
.sc-approved   { background: var(--c-success-bg);  color: var(--c-success); }
.sc-conditional{ background: var(--c-warning-bg);  color: var(--c-warning); }
.sc-rejected   { background: var(--c-danger-bg);   color: var(--c-danger);  }

/* ===== loading/error ===== */
.rd-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  flex: 1;
  color: var(--c-text-3);
  font-size: 14px;
}
.spin { animation: spin 1s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

/* ===== 主体双栏 ===== */
.rd-main {
  flex: 1;
  display: flex;
  overflow: hidden;
  gap: 0;
}

/* 主体容器(横幅 + 主区) */
.rd-main-wrap {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  min-height: 0;
}

/* 上次退回原因横幅 */
.rd-reject-banner {
  display: flex;
  align-items: flex-start;
  gap: var(--s-2);
  padding: var(--s-3) var(--s-5);
  background: var(--c-warning-bg);
  border-bottom: 1px solid var(--c-warning);
  color: var(--c-text);
  flex-shrink: 0;
}

.rd-version-banner {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 14px;
  margin: 0 0 var(--s-3);
  background: var(--c-primary-bg);
  border: 1px solid color-mix(in srgb, var(--c-primary) 25%, transparent);
  border-radius: var(--r-md);
  color: var(--c-primary);
  font-size: 12px;
  line-height: 1.4;
}
.rd-version-banner strong {
  font-weight: 600;
  font-family: var(--font-mono, 'SF Mono', Consolas, monospace);
}
.rd-reject-icon { color: var(--c-warning); flex-shrink: 0; margin-top: 2px; }
.rd-reject-main { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px; }
.rd-reject-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--c-warning);
  display: flex;
  align-items: center;
  gap: var(--s-1);
  flex-wrap: wrap;
}
.rd-reject-meta {
  font-size: 11px;
  font-weight: 500;
  color: var(--c-text-3);
}
.rd-reject-body {
  font-size: 13px;
  color: var(--c-text);
  line-height: 1.55;
  white-space: pre-wrap;
}

/* 成片审核:FinalReviewBody 自己管双栏,父级只做 padding 容器 */
.rd-main-final {
  /* FinalReviewBody 自己管 padding 和滚动,这里不要加任何 padding */
  overflow: hidden;
  padding: 0;
}

/* 左栏 */
.rd-left {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: var(--s-4) var(--s-5) var(--s-20);
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
}

/* 右栏 */
.rd-right {
  width: 280px;
  flex-shrink: 0;
  border-left: 1px solid var(--c-border);
  overflow-y: auto;
  padding: var(--s-4);
  background: var(--c-surface);
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
}

/* ===== 严重度统计卡 ===== */
.sev-stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: var(--s-2);
}
.sev-stat {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: var(--s-2) var(--s-1);
  border-radius: var(--r-sm);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
}
.sev-num {
  font-size: 18px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  line-height: 1;
}
.sev-name {
  font-size: 11px;
  color: var(--c-text-3);
}
.sev-stat--critical .sev-num   { color: var(--c-danger); }
.sev-stat--critical            { border-color: var(--c-danger-bg); background: var(--c-danger-bg); }
.sev-stat--suggestion .sev-num { color: var(--c-warning); }
.sev-stat--suggestion          { border-color: var(--c-warning-bg); background: var(--c-warning-bg); }
.sev-stat--positive .sev-num   { color: var(--c-success); }
.sev-stat--positive            { border-color: var(--c-success-bg); background: var(--c-success-bg); }

/* ===== 分镜卡片 ===== */
.section-block,
.shot-block {
  flex-shrink: 0;
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  overflow: hidden;
  background: var(--c-surface);
}

.section-label {
  padding: var(--s-2) var(--s-4);
  font-size: 11px;
  font-weight: 600;
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.05em;
  background: var(--c-surface-2);
  border-bottom: 1px solid var(--c-border);
}

.shot-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-2);
  padding: var(--s-2) var(--s-3) var(--s-2) var(--s-4);
  background: var(--c-surface-2);
  border-bottom: 1px solid var(--c-border);
}
.shot-header-left {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  min-width: 0;
}
.shot-index {
  font-size: 12px;
  font-weight: 600;
  color: var(--c-primary);
  flex-shrink: 0;
}
.shot-title {
  font-size: 12px;
  font-weight: 500;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.shot-time {
  font-size: 11px;
  color: var(--c-text-3);
  flex-shrink: 0;
}
.shot-dur {
  font-size: 11px;
  color: var(--c-text-3);
}

/* 分镜/总体批注添加按钮（头部右侧） */
.section-label-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--s-2) var(--s-3) var(--s-2) var(--s-4);
  background: var(--c-surface-2);
  border-bottom: 1px solid var(--c-border);
}
.shot-add-btn {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 11px;
  color: var(--c-primary);
  background: var(--c-primary-bg);
  border: 1px solid color-mix(in srgb, var(--c-primary) 25%, transparent);
  border-radius: var(--r-sm);
  padding: 3px 8px;
  cursor: pointer;
  flex-shrink: 0;
  transition: background 0.12s;
}
.shot-add-btn:hover { background: color-mix(in srgb, var(--c-primary) 18%, transparent); }

.shot-content {
  padding: var(--s-3) var(--s-4);
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  border-bottom: 1px solid var(--c-border);
}
.shot-field { display: flex; flex-direction: column; gap: 2px; }
.field-label {
  font-size: 11px;
  font-weight: 500;
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.04em;
}
.field-value {
  font-size: 13px;
  color: var(--c-text);
  line-height: 1.55;
  margin: 0;
  white-space: pre-wrap;
}
.field-value--muted {
  color: var(--c-text-2);
}
.shot-params {
  display: flex;
  flex-wrap: wrap;
  gap: var(--s-1);
  margin-top: 2px;
}
.param-tag {
  padding: 2px 8px;
  border-radius: 100px;
  font-size: 11px;
  background: var(--c-surface-2);
  color: var(--c-text-2);
  border: 1px solid var(--c-border);
}
.param-tag--sfx {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  border-color: color-mix(in srgb, var(--c-primary) 20%, transparent);
}

/* V43 · 分镜预览帧（只读展示，点击查看原图） */
.shot-preview {
  display: block;
  width: 160px;
  aspect-ratio: 16 / 9;
  border-radius: var(--r-md);
  overflow: hidden;
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  margin-bottom: var(--s-1);
  cursor: zoom-in;
  transition: border-color var(--dur-fast), box-shadow var(--dur-fast);
}
.shot-preview:hover {
  border-color: color-mix(in srgb, var(--c-primary) 40%, var(--c-border));
  box-shadow: var(--sh-1);
}
.shot-preview img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.shot-comments {
  padding: var(--s-3) var(--s-4);
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
}

/* ===== 批注 ===== */
.comment-list { display: flex; flex-direction: column; gap: var(--s-2); padding: var(--s-3) var(--s-4); }

.comment-item {
  border-left: 3px solid var(--c-border);
  padding: var(--s-2) var(--s-3);
  border-radius: 0 var(--r-sm) var(--r-sm) 0;
  background: var(--c-surface-2);
}
.sev-critical   { border-left-color: var(--c-danger); }
.sev-positive   { border-left-color: var(--c-success); }
.sev-suggestion { border-left-color: var(--c-primary); }

.comment-head {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  margin-bottom: 4px;
  flex-wrap: wrap;
}
.sev-icon { flex-shrink: 0; }
.comment-author { font-size: 12px; font-weight: 600; color: var(--c-text); }
.comment-time   { font-size: 11px; color: var(--c-text-3); margin-left: auto; }
.comment-body   { font-size: 13px; color: var(--c-text-2); line-height: 1.5; margin: 0; }

/* 严重度文字徽章 */
.sev-badge {
  display: inline-block;
  padding: 1px 6px;
  border-radius: 100px;
  font-size: 10px;
  font-weight: 500;
  flex-shrink: 0;
}
.sev-badge--critical   { background: var(--c-danger-bg);  color: var(--c-danger);  }
.sev-badge--suggestion { background: var(--c-warning-bg); color: var(--c-warning); }
.sev-badge--positive   { background: var(--c-success-bg); color: var(--c-success); }

.resolved-tag {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 100px;
  background: var(--c-success-bg);
  color: var(--c-success);
}
.resolve-btn {
  display: flex;
  align-items: center;
  gap: 2px;
  font-size: 11px;
  color: var(--c-text-2);
  background: none;
  border: 1px solid var(--c-border);
  border-radius: 100px;
  padding: 1px 8px;
  cursor: pointer;
  transition: all 0.12s;
}
.resolve-btn:hover:not(:disabled) { border-color: var(--c-success); color: var(--c-success); }
.resolve-btn:disabled { opacity: .4; cursor: not-allowed; }

/* 回复 */
.reply-list { display: flex; flex-direction: column; gap: 4px; margin-top: var(--s-2); }
.reply-item {
  display: flex;
  align-items: flex-start;
  gap: 4px;
  font-size: 12px;
  color: var(--c-text-2);
}
.reply-icon   { flex-shrink: 0; margin-top: 2px; color: var(--c-text-3); }
.reply-author { font-weight: 600; color: var(--c-text); flex-shrink: 0; }
.reply-body   { line-height: 1.45; }

.reply-input-wrap { margin-top: 4px; }
.reply-trigger {
  display: flex;
  align-items: center;
  gap: 3px;
  font-size: 11px;
  color: var(--c-text-3);
  background: none;
  border: none;
  cursor: pointer;
  padding: 2px 4px;
  border-radius: var(--r-sm);
  transition: color 0.12s;
}
.reply-trigger:hover { color: var(--c-primary); }

/* 内嵌批注表单 */
.comment-form--inline { padding: var(--s-3) var(--s-4); }

.comment-input-group { display: flex; flex-direction: column; gap: var(--s-2); }

.severity-tabs { display: flex; gap: var(--s-1); }
.sev-tab {
  padding: 3px 10px;
  font-size: 11px;
  border: 1px solid var(--c-border);
  border-radius: 100px;
  background: transparent;
  color: var(--c-text-2);
  cursor: pointer;
  transition: all 0.12s;
}
.sev-tab:hover { background: var(--c-surface-2); }
.sev-tab-on { background: var(--c-primary); color: #fff; border-color: var(--c-primary); }

.comment-form-actions { display: flex; justify-content: flex-end; gap: var(--s-2); }

.btn-cancel {
  padding: 5px 14px;
  font-size: 13px;
  background: none;
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  color: var(--c-text-2);
  cursor: pointer;
  transition: background 0.12s;
}
.btn-cancel:hover { background: var(--c-surface-2); }

.btn-submit {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 5px 14px;
  font-size: 13px;
  background: var(--c-primary);
  border: none;
  border-radius: var(--r-sm);
  color: #fff;
  cursor: pointer;
  transition: opacity 0.12s;
}
.btn-submit:disabled { opacity: .5; cursor: not-allowed; }

/* 没有分镜占位 */
.no-shots {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-10) 0;
  color: var(--c-text-3);
  font-size: 14px;
}

/* ===== 右栏信息卡片 ===== */
.info-card {
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  padding: var(--s-3) var(--s-4);
  background: var(--c-surface-2);
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
}
.info-section-title {
  font-size: 11px;
  font-weight: 600;
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.05em;
  margin-bottom: 4px;
}
.info-row { display: flex; align-items: baseline; gap: var(--s-2); }
.info-label { font-size: 12px; color: var(--c-text-3); flex-shrink: 0; width: 60px; }
.info-value { font-size: 13px; color: var(--c-text); }
.info-note  { font-size: 12px; color: var(--c-text-2); line-height: 1.5; }

/* 进度条 */
.progress-bar-wrap { display: flex; flex-direction: column; gap: var(--s-1); }
.progress-bar {
  height: 6px;
  background: var(--c-border);
  border-radius: 100px;
  overflow: hidden;
}
.progress-fill {
  height: 100%;
  background: var(--c-primary);
  border-radius: 100px;
  transition: width 0.3s ease;
}
.progress-label { font-size: 11px; color: var(--c-text-3); }

/* 审核结论 */
.verdict-result {
  font-size: 15px;
  font-weight: 700;
  padding: var(--s-2) 0;
}
.vr-approved    { color: var(--c-success); }
.vr-conditional { color: var(--c-warning); }
.vr-rejected    { color: var(--c-danger);  }
.verdict-summary { font-size: 13px; color: var(--c-text-2); line-height: 1.5; }

/* ===== 底部审核操作栏（左栏 sticky） ===== */
.rd-verdict-bar {
  position: sticky;
  bottom: 0;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: var(--s-2);
  padding: var(--s-3) var(--s-4);
  background: var(--c-surface);
  border-top: 1px solid var(--c-border);
  box-shadow: 0 -2px 12px rgba(0, 0, 0, 0.06);
  flex-shrink: 0;
}
.verdict-bar-btn {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: 7px 16px;
  font-size: 13px;
  font-weight: 500;
  border-radius: var(--r-md);
  cursor: pointer;
  transition: all 0.15s;
  border: 1.5px solid transparent;
}
.verdict-bar-btn:hover { transform: translateY(-1px); }
.vbar-reject {
  background: var(--c-danger-bg);
  color: var(--c-danger);
  border-color: color-mix(in srgb, var(--c-danger) 30%, transparent);
}
.vbar-reject:hover { background: color-mix(in srgb, var(--c-danger) 18%, transparent); }
.vbar-conditional {
  background: var(--c-warning-bg);
  color: var(--c-warning);
  border-color: color-mix(in srgb, var(--c-warning) 30%, transparent);
}
.vbar-conditional:hover { background: color-mix(in srgb, var(--c-warning) 18%, transparent); }
.vbar-approve {
  background: var(--c-success);
  color: #fff;
  border-color: var(--c-success);
  box-shadow: 0 2px 8px rgba(47, 169, 90, 0.35);
}
.vbar-approve:hover { background: color-mix(in srgb, var(--c-success) 85%, #000); }

/* ===== 右栏：审核摘要 ===== */
.summary-person-row {
  display: flex;
  align-items: center;
  gap: var(--s-2);
}
.person-avatar {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-size: 12px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  border: 1px solid color-mix(in srgb, var(--c-primary) 20%, transparent);
}
.person-avatar--reviewer {
  background: var(--c-surface-2);
  color: var(--c-text-2);
  border-color: var(--c-border);
}
.person-meta {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
}
.person-name { font-size: 13px; font-weight: 600; color: var(--c-text); }
.person-sub  { font-size: 11px; color: var(--c-text-3); }

.info-value--mono {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  font-family: var(--font-mono);
  font-size: 12px;
}
.iter-badge {
  font-family: var(--font-sans);
  font-size: 10px;
  color: var(--c-text-3);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: 100px;
  padding: 1px 6px;
}

/* 紧急度徽章 */
.urgency-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 2px 8px;
  border-radius: 100px;
  font-size: 12px;
  font-weight: 500;
}
.urgency-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  flex-shrink: 0;
}
.urgency-high       { background: var(--c-danger-bg);  color: var(--c-danger);  }
.urgency-high .urgency-dot  { background: var(--c-danger);  }
.urgency-normal     { background: var(--c-warning-bg); color: var(--c-warning); }
.urgency-normal .urgency-dot { background: var(--c-warning); }
.urgency-low        { background: var(--c-surface-2);  color: var(--c-text-3);  }
.urgency-low .urgency-dot   { background: var(--c-text-3);  }

/* ===== 右栏：批注快览 ===== */
.comment-quick-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.cql-item {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  padding: 5px var(--s-2);
  border-radius: var(--r-sm);
  cursor: pointer;
  background: none;
  border: none;
  text-align: left;
  width: 100%;
  transition: background 0.12s;
}
.cql-item:hover { background: var(--c-surface-2); }
.cql-loc {
  font-size: 11px;
  font-weight: 600;
  color: var(--c-primary);
  flex-shrink: 0;
  width: 46px;
}
.cql-sev {
  font-size: 10px;
  padding: 1px 5px;
  border-radius: 100px;
  flex-shrink: 0;
}
.cql-sev--critical   { background: var(--c-danger-bg);  color: var(--c-danger);  }
.cql-sev--suggestion { background: var(--c-warning-bg); color: var(--c-warning); }
.cql-sev--positive   { background: var(--c-success-bg); color: var(--c-success); }
.cql-preview {
  font-size: 11px;
  color: var(--c-text-2);
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
  flex: 1;
}
.anno-delete-btn {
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
  opacity: 0;
  transition: background 0.14s, color 0.14s, opacity 0.14s;
}
.comment-item:hover .anno-delete-btn { opacity: 1; }
.anno-delete-btn:hover {
  background: color-mix(in srgb, var(--c-danger) 8%, transparent);
  color: var(--c-danger);
  opacity: 1;
}
.anno-delete-btn:disabled { opacity: 0.3; cursor: not-allowed; }

.cql-expand-btn {
  font-size: 11px;
  color: var(--c-primary);
  background: none;
  border: none;
  cursor: pointer;
  text-align: center;
  padding: var(--s-1) 0;
  width: 100%;
  transition: opacity 0.12s;
}
.cql-expand-btn:hover { opacity: 0.75; }

/* ===== 右栏：审核历史 ===== */
.history-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  background: none;
  border: none;
  cursor: pointer;
  padding: 0;
}
.history-chevron {
  color: var(--c-text-3);
  transition: transform 0.2s;
}
.history-chevron--open { transform: rotate(90deg); }
.history-list {
  display: flex;
  flex-direction: column;
  gap: var(--s-1);
  margin-top: var(--s-2);
}
.history-item {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: 5px var(--s-2);
  border-radius: var(--r-sm);
  font-size: 12px;
}
.history-item--rejected {
  background: var(--c-danger-bg);
  color: var(--c-danger);
}
.history-item--current {
  background: var(--c-primary-bg);
  color: var(--c-primary);
}
.history-ver  { font-weight: 600; font-family: var(--font-mono); flex-shrink: 0; }
.history-label { flex: 1; }
.history-time  { font-size: 10px; opacity: 0.7; }

/* 右栏：统计卡无批注状态 */
.sev-stat--unannotated .sev-num { color: var(--c-text-3); }
.sev-stat--unannotated { border-color: var(--c-border); background: var(--c-surface-2); }

/* 触发器激活态 */
.shot-add-btn--active {
  background: var(--c-primary);
  color: #fff;
  border-color: var(--c-primary);
}
.reply-trigger--active { color: var(--c-primary); }

/* ===== 内联批注表单 ===== */
.inline-comment-form {
  padding: var(--s-3) var(--s-4);
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  border-top: 1px solid var(--c-border);
  background: var(--c-surface-2);
}

.inline-comment-form--reply {
  padding: var(--s-2) var(--s-3);
  border-top: none;
  border-radius: var(--r-sm);
  margin-top: var(--s-1);
  background: var(--c-surface);
  border: 1px solid var(--c-border);
}

.inline-comment-form--section {
  border-top: none;
  border-radius: 0 0 var(--r-md) var(--r-md);
}

.inline-form-actions {
  display: flex;
  justify-content: flex-end;
  gap: var(--s-2);
}

/* 内联表单无动画：直接 v-if 展示，避免 Transition + overflow:hidden 的渲染冲突 */

/* ===== 审核结论确认浮层 ===== */
.verdict-overlay {
  position: fixed;
  inset: 0;
  background: var(--c-overlay-strong);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 9999;
}
.verdict-modal {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  padding: var(--s-6);
  width: 400px;
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
  box-shadow: var(--sh-4);
}
.vm-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--c-text);
  margin: 0;
}
.vm-verdict-label {
  font-size: 14px;
  font-weight: 600;
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
}
.vr-approved.vm-verdict-label    { background: var(--c-success-bg); }
.vr-conditional.vm-verdict-label { background: var(--c-warning-bg); }
.vr-rejected.vm-verdict-label    { background: var(--c-danger-bg);  }
.vm-label { font-size: 12px; color: var(--c-text-2); }
.vm-label-inline { font-size: 12px; color: var(--c-text-2); flex-shrink: 0; }

/* V29 · 评分星级行(仅成片审核) */
.vm-rate-row {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  padding: var(--s-2) 0;
}
.vm-stars {
  display: flex;
  align-items: center;
  gap: 4px;
}
.vm-star {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border: none;
  background: transparent;
  color: var(--c-text-3);
  cursor: pointer;
  border-radius: var(--r-sm);
  transition: color 0.12s, background 0.12s;
}
.vm-star:hover { background: var(--c-surface-2); }
.vm-star-on { color: var(--c-warning); }
.vm-score-num {
  margin-left: var(--s-2);
  font-size: 13px;
  font-weight: 600;
  color: var(--c-warning);
  font-variant-numeric: tabular-nums;
}
.vm-error {
  font-size: 12px;
  color: var(--c-danger, #e53935);
  margin: var(--s-1) 0 0;
}
.vm-actions {
  display: flex;
  justify-content: flex-end;
  gap: var(--s-2);
  margin-top: var(--s-1);
}
.btn-confirm {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 6px 18px;
  font-size: 13px;
  font-weight: 500;
  border: none;
  border-radius: var(--r-sm);
  cursor: pointer;
  color: #fff;
  transition: opacity 0.12s;
}
.btn-confirm:disabled { opacity: .5; cursor: not-allowed; }
.btn-approved    { background: var(--c-success); }
.btn-conditional { background: var(--c-warning); }
.btn-rejected    { background: var(--c-danger);  }
</style>
