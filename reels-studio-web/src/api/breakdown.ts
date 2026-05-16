import http, { type ApiResult } from './http'

/**
 * P05 拉片工作台 · AI 爆点分析 + 爆点 CRUD + 评论 API。
 */

export type HotspotTaskStatus = 'pending' | 'running' | 'completed' | 'failed'

export interface HotspotAnalyzeResponse {
  taskId: string
  status: HotspotTaskStatus
}

export interface HotspotTaskVo {
  taskId: string
  assetId: number
  status: HotspotTaskStatus
  progress: number
  progressMessage: string | null
  errorMessage: string | null
  rangeStartMs: number | null
  rangeEndMs: number | null
  startedAt: string | null
  finishedAt: string | null
  createdAt: string
}

export interface HotspotVo {
  hotspotId: string
  assetId: number
  startMs: number
  endMs: number
  title: string | null
  category: string | null
  productDisplay: string | null
  keyElements: string | null
  contentStrategy: string | null
  productionSkill: string | null
  hotspotRelation: string | null
  tags: string[]
  score: number | null
  source: 'ai' | 'manual'
}

export interface HotspotCommentVo {
  commentId: string
  hotspotId: string
  parentId: string | null
  content: string
  mentions: number[] | null
  createdBy: number
  createdByName: string | null
  createdByAvatar: string | null
  createdAt: string
  updatedAt: string
}

export interface HotspotAnalyzeRequest {
  startMs?: number
  endMs?: number
  /** true = 保留现有 AI 爆点追加;false/undefined = 清掉同区间旧 AI 爆点后写入 */
  keepExisting?: boolean
}

export interface HotspotUpsertRequest {
  startMs?: number
  endMs?: number
  title?: string | null
  category?: string | null
  productDisplay?: string | null
  keyElements?: string | null
  contentStrategy?: string | null
  productionSkill?: string | null
  hotspotRelation?: string | null
  tags?: string[]
  score?: number | null
}

export interface HotspotCommentRequest {
  content: string
  parentId?: string | null
  mentions?: number[]
}

// ───────────── 任务中心(V28)

export interface HotspotTaskListItem {
  taskId: string
  assetId: number
  assetName: string | null
  thumbnailUrl: string | null
  format: string | null
  duration: number | null
  resolution: string | null
  fileSize: number | null
  status: HotspotTaskStatus
  progress: number | null
  progressMessage: string | null
  errorMessage: string | null
  rangeStartMs: number | null
  rangeEndMs: number | null
  startedAt: string | null
  finishedAt: string | null
  createdAt: string
}

export interface HotspotTaskListResult {
  items: HotspotTaskListItem[]
  total: number
  page: number
  pageSize: number
}

export interface HotspotTaskListQuery {
  /** 不传 = 默认 pending+running+failed; 'all' = 全量; 多值逗号分隔 */
  status?: string
  page?: number
  pageSize?: number
}

/** GET /api/v1/breakdown/hotspot-tasks · V28 任务中心列表 */
export function listHotspotTasks(query: HotspotTaskListQuery = {}) {
  return http.get<ApiResult<HotspotTaskListResult>>('/v1/breakdown/hotspot-tasks', { params: query })
}

/** DELETE /api/v1/breakdown/hotspot-tasks/{taskId} · V28 删除任务记录(running 不允许) */
export function deleteHotspotTask(taskId: string) {
  return http.delete<ApiResult<void>>(`/v1/breakdown/hotspot-tasks/${taskId}`)
}

/** DELETE /api/v1/breakdown/hotspot-tasks/completed · 一键清除已结束的爆款任务(completed / cancelled / failed) */
export function clearCompletedHotspotTasks() {
  return http.delete<ApiResult<number>>('/v1/breakdown/hotspot-tasks/completed')
}

// ───────────── 任务

/** POST /api/v1/breakdown/{assetId}/hotspot-analyze */
export function startHotspotAnalyze(assetId: number, req?: HotspotAnalyzeRequest) {
  return http.post<ApiResult<HotspotAnalyzeResponse>>(
    `/v1/breakdown/${assetId}/hotspot-analyze`,
    req ?? {},
  )
}

/** GET /api/v1/breakdown/hotspot-tasks/{taskId} */
export function getHotspotTask(taskId: string) {
  return http.get<ApiResult<HotspotTaskVo>>(`/v1/breakdown/hotspot-tasks/${taskId}`)
}

/** GET /api/v1/breakdown/{assetId}/hotspot-task/active · 状态恢复 */
export function getActiveHotspotTask(assetId: number) {
  return http.get<ApiResult<HotspotTaskVo | null>>(`/v1/breakdown/${assetId}/hotspot-task/active`)
}

// ───────────── 爆点

/** GET /api/v1/breakdown/{assetId}/hotspots */
export function listHotspots(assetId: number) {
  return http.get<ApiResult<HotspotVo[]>>(`/v1/breakdown/${assetId}/hotspots`)
}

/** POST /api/v1/breakdown/{assetId}/hotspots · 创建手动爆点 */
export function createHotspot(assetId: number, req: HotspotUpsertRequest) {
  return http.post<ApiResult<HotspotVo>>(`/v1/breakdown/${assetId}/hotspots`, req)
}

/** PATCH /api/v1/breakdown/hotspots/{hotspotId} · 编辑爆点 */
export function updateHotspot(hotspotId: string, req: HotspotUpsertRequest) {
  return http.patch<ApiResult<HotspotVo>>(`/v1/breakdown/hotspots/${hotspotId}`, req)
}

/** DELETE /api/v1/breakdown/hotspots/{hotspotId} · 删除爆点 */
export function deleteHotspot(hotspotId: string) {
  return http.delete<ApiResult<void>>(`/v1/breakdown/hotspots/${hotspotId}`)
}

// ───────────── 评论

/** GET /api/v1/breakdown/hotspots/{hotspotId}/comments */
export function listHotspotComments(hotspotId: string) {
  return http.get<ApiResult<HotspotCommentVo[]>>(`/v1/breakdown/hotspots/${hotspotId}/comments`)
}

/** POST /api/v1/breakdown/hotspots/{hotspotId}/comments · 发布评论 */
export function createHotspotComment(hotspotId: string, req: HotspotCommentRequest) {
  return http.post<ApiResult<HotspotCommentVo>>(
    `/v1/breakdown/hotspots/${hotspotId}/comments`,
    req,
  )
}

/** PATCH /api/v1/breakdown/hotspot-comments/{commentId} · 编辑评论 */
export function updateHotspotComment(commentId: string, req: HotspotCommentRequest) {
  return http.patch<ApiResult<HotspotCommentVo>>(
    `/v1/breakdown/hotspot-comments/${commentId}`,
    req,
  )
}

/** DELETE /api/v1/breakdown/hotspot-comments/{commentId} · 删除评论 */
export function deleteHotspotComment(commentId: string) {
  return http.delete<ApiResult<void>>(`/v1/breakdown/hotspot-comments/${commentId}`)
}
