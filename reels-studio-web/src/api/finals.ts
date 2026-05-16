/**
 * 成品(finals)API 客户端 · TASK-M2-011 FE 完整 CRUD
 * 契约:collab/api-contracts/finals.http(stable 2026-04-12 · curl 48/48)
 * BE handoff:TASK-M2-011 BE 实装闭环
 */
import http, { type ApiResult, type ApiPageResult } from './http'

export type FinalsStatus = 'draft' | 'pending_review' | 'in_review' | 'approved' | 'rejected' | 'published' | 'archived'

/** GET /api/v1/finals/{id} 详情 · 含 videoUrl(presigned) */
export interface FinalsDetailDTO {
  id: number
  finalId: string             // FIN-YYYY-MM-XXXXX
  title: string
  description: string | null
  status: FinalsStatus
  scriptId: number | null
  scriptVersion: string | null
  videoAssetId: number
  videoUrl: string | null     // presigned · M2-009 播放器需要
  videoFormat: string | null  // mp4 / mov …
  coverAssetId: number | null
  coverUrl: string | null     // presigned
  durationSeconds: number | null
  currentReviewId: number | null
  /** 最新一条审核(current_review_id)的 score · 1-5 · 可空 */
  latestReviewScore: number | null
  publishCount: number
  createdBy: { id: number; name: string }
  createdAt: string
  updatedAt: string
}

/** GET /api/v1/finals/{id} */
export function getFinals(id: number) {
  return http.get<ApiResult<FinalsDetailDTO>>(`/v1/finals/${id}`)
}

/** GET /api/v1/finals?... 列表条目 */
export interface FinalsListItemDTO {
  id: number
  finalId: string
  title: string
  status: FinalsStatus
  scriptId: number | null
  scriptVersion: string | null
  videoAssetId: number
  coverUrl: string | null
  durationSeconds: number | null
  currentReviewId: number | null
  /** 最新一条审核(current_review_id)的 score · 1-5 · 可空 */
  latestReviewScore: number | null
  publishCount: number
  createdBy: { id: number; name: string }
  createdAt: string
  updatedAt: string
}

export interface ListFinalsQuery {
  status?: FinalsStatus
  scriptId?: number
  creatorId?: number
  keyword?: string
  createdAfter?: string
  createdBefore?: string
  page?: number
  size?: number
  sort?: string
}

/** GET /api/v1/finals */
export function listFinals(query?: ListFinalsQuery) {
  return http.get<ApiPageResult<FinalsListItemDTO>>('/v1/finals', { params: query })
}

/** POST /api/v1/finals · 创建成品(M2-011) */
export interface CreateFinalsRequest {
  title: string
  description?: string
  scriptId?: number
  videoAssetId: number
  coverAssetId?: number
  usedAssetIds?: number[]
}

export function createFinals(payload: CreateFinalsRequest) {
  return http.post<ApiResult<FinalsDetailDTO>>('/v1/finals', payload)
}

/** PUT /api/v1/finals/{id} · 更新元数据(M2-011) */
export interface UpdateFinalsRequest {
  title?: string
  description?: string
  coverAssetId?: number | null
}

export function updateFinals(id: number, payload: UpdateFinalsRequest) {
  return http.put<ApiResult<FinalsDetailDTO>>(`/v1/finals/${id}`, payload)
}

/** DELETE /api/v1/finals/{id} · 软删(M2-011) */
export function deleteFinals(id: number) {
  return http.delete<ApiResult<null>>(`/v1/finals/${id}`)
}

/** GET /api/v1/finals/{id}/assets · 素材引用列表(M2-011) */
export interface FinalsUsedAssetDTO {
  id: number
  assetId: number
  assetCode: string
  title: string
  thumbnailUrl: string | null
  duration: number | null
  source: 'script' | 'manual' | 'auto'
  usageCreatedAt: string
}

export function getFinalAssets(id: number) {
  return http.get<ApiResult<FinalsUsedAssetDTO[]>>(`/v1/finals/${id}/assets`)
}

/** POST /api/v1/finals/{id}/submit-review · 提交成片审核(M2-010) */
export interface SubmitFinalReviewRequest {
  reviewerId?: number
  urgency?: 'low' | 'normal' | 'high'
  note?: string
}

export interface SubmitFinalReviewResponseDTO {
  id: number
  finalId: string
  status: FinalsStatus
  submittedAt: string
  reviewId: string     // REV-YYYY-MM-XXXXX
}

export function submitFinalReview(id: number, payload?: SubmitFinalReviewRequest) {
  return http.post<ApiResult<SubmitFinalReviewResponseDTO>>(`/v1/finals/${id}/submit-review`, payload)
}
