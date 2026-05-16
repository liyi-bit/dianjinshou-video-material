/**
 * 审核模块类型 · TASK-M2-008
 * 契约来源:collab/api-contracts/review.http(stable 2026-04-11 · curl 77/77)
 * 后端 handoff:TASK-M2-007 BE 实装闭环
 *
 * 状态机(改造 9):
 *   pending → in_review → approved | conditional | rejected
 */

// ===== 枚举 =====
export type ReviewStatus   = 'pending' | 'in_review' | 'approved' | 'conditional' | 'rejected'
export type ReviewUrgency  = 'low' | 'normal' | 'high'
export type ReviewVerdict  = 'approved' | 'conditional' | 'rejected'
export type CommentSeverity = 'critical' | 'suggestion' | 'positive'
export type ReviewTargetType = 'script' | 'final'

// ===== 批注 DTO =====
export interface ReviewCommentDTO {
  id: number
  reviewId: number
  parentCommentId: number | null
  shotIndex: number | null        // 脚本审核定位
  timestampSeconds: number | null // 成片审核定位
  severity: CommentSeverity
  content: string
  mentionedUserIds: number[]
  resolved: boolean
  resolvedAt: string | null
  resolvedBy: number | null
  authorId: number
  authorName: string
  createdAt: string
  updatedAt: string
}

// ===== 列表 DTO =====
export interface ReviewListItemDTO {
  id: number
  reviewId: string              // REV-YYYY-MM-XXXXX
  targetType: ReviewTargetType
  targetId: number
  targetTitle: string
  targetVersion: string | null
  submitterId: number
  submitterName: string
  reviewerId: number | null
  reviewerName: string | null
  urgency: ReviewUrgency
  status: ReviewStatus
  verdict: ReviewVerdict | null
  /** V29 · 审核评分 1-5,可空 · 仅成片审核 */
  score: number | null
  totalComments: number
  resolvedComments: number
  note: string | null
  createdAt: string
  updatedAt: string
}

// ===== 详情 DTO =====
export interface ReviewDetailDTO extends ReviewListItemDTO {
  summary: string | null
  resolvedAt: string | null
  comments: ReviewCommentDTO[]
  // 改造 11:同 target 上一次 rejected 评审的退回原因(顶部黄色横幅)
  lastRejectReason: string | null
  lastRejectVersion: string | null
  lastRejectReviewer: string | null
  lastRejectAt: string | null
  /** 成片审核关联脚本 id(targetType='final' 才有值) · 侧栏脚本跟读面板用 */
  scriptId: number | null
  /** 成片审核关联脚本标题 */
  scriptTitle: string | null
}

// ===== 响应体 =====
export interface VerdictResponseDTO {
  reviewId: string
  verdict: ReviewVerdict
  /** V29 · 审核评分 1-5,可空 */
  score: number | null
  resolvedComments: number
  totalComments: number
  unresolvedCritical: number
}

export interface NeighborItemDTO {
  id: number
  reviewId: string
}

export interface NeighborDTO {
  current: NeighborItemDTO
  prev: NeighborItemDTO | null
  next: NeighborItemDTO | null
}

// ===== 请求体 =====
export interface ListReviewsQuery {
  status?: ReviewStatus
  type?: ReviewTargetType
  urgency?: ReviewUrgency
  scope?: 'mine_submitted' | 'mine_assigned' | 'all'
  createdAfter?: string
  createdBefore?: string
  page?: number
  size?: number
  sort?: string
}

export interface AddCommentRequest {
  parentCommentId?: number
  shotIndex?: number
  timestampSeconds?: number
  severity: CommentSeverity
  content: string
  mentionedUserIds?: number[]
}

export interface EditCommentRequest {
  content: string
  severity?: CommentSeverity
  mentionedUserIds?: number[]
}

export interface VerdictRequest {
  verdict: ReviewVerdict
  summary?: string
  /** V29 · 审核评分 1-5,可空 · 仅成片审核传 */
  score?: number
  notifyViaFeishu?: boolean
}

// ===== 本地辅助 =====
export const STATUS_LABELS: Record<ReviewStatus, string> = {
  pending:     '待审核',
  in_review:   '审核中',
  approved:    '已通过',
  conditional: '有条件',
  rejected:    '需修改',
}

export const URGENCY_LABELS: Record<ReviewUrgency, string> = {
  high:   '🔴 加急',
  normal: '🟡 正常',
  low:    '🟢 不急',
}

export const SEVERITY_LABELS: Record<CommentSeverity, string> = {
  critical:   '严重',
  suggestion: '建议',
  positive:   '正面',
}

export const VERDICT_LABELS: Record<ReviewVerdict, string> = {
  approved:    '通过',
  conditional: '有条件通过',
  rejected:    '退回修改',
}
