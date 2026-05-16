/**
 * 审核模块 API 客户端 · TASK-M2-008
 * 契约:collab/api-contracts/review.http(stable 2026-04-11 · curl 77/77)
 * BE handoff:TASK-M2-007 BE 实装闭环
 *
 * 9 端点:
 *   GET    /v1/reviews                     列表(分页+筛选)
 *   GET    /v1/reviews/{id}                详情(含 comments)
 *   POST   /v1/reviews/{id}/start          开始审核(pending → in_review)
 *   POST   /v1/reviews/{id}/comments       添加批注
 *   PUT    /v1/reviews/{id}/comments/{cid} 编辑批注
 *   POST   /v1/reviews/{id}/comments/{cid}/resolve  解决批注
 *   POST   /v1/reviews/{id}/verdict        提交审核结果
 *   GET    /v1/reviews/{id}/neighbors      获取相邻审核项
 */
import http, { type ApiResult, type ApiPageResult } from './http'
import type {
  ReviewListItemDTO,
  ReviewDetailDTO,
  VerdictResponseDTO,
  NeighborDTO,
  ReviewCommentDTO,
  ListReviewsQuery,
  AddCommentRequest,
  EditCommentRequest,
  VerdictRequest,
} from '@/types/review'

export function listReviews(query?: ListReviewsQuery) {
  return http.get<ApiPageResult<ReviewListItemDTO>>('/v1/reviews', { params: query })
}

export function getReview(id: number) {
  return http.get<ApiResult<ReviewDetailDTO>>(`/v1/reviews/${id}`)
}

export function startReview(id: number) {
  return http.post<ApiResult<ReviewDetailDTO>>(`/v1/reviews/${id}/start`)
}

export function addComment(id: number, payload: AddCommentRequest) {
  return http.post<ApiResult<ReviewCommentDTO>>(`/v1/reviews/${id}/comments`, payload)
}

export function editComment(id: number, commentId: number, payload: EditCommentRequest) {
  return http.put<ApiResult<ReviewCommentDTO>>(
    `/v1/reviews/${id}/comments/${commentId}`,
    payload,
  )
}

export function resolveComment(id: number, commentId: number) {
  return http.post<ApiResult<ReviewCommentDTO>>(
    `/v1/reviews/${id}/comments/${commentId}/resolve`,
  )
}

export function deleteComment(commentId: number) {
  return http.delete<ApiResult<void>>(`/v1/reviews/comments/${commentId}`)
}

export function submitVerdict(id: number, payload: VerdictRequest) {
  return http.post<ApiResult<VerdictResponseDTO>>(`/v1/reviews/${id}/verdict`, payload)
}

export function getNeighbors(id: number) {
  return http.get<ApiResult<NeighborDTO>>(`/v1/reviews/${id}/neighbors`)
}
