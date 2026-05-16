import http, { type ApiPageResult, type ApiResult } from './http'
import type { AssetListItemDTO, AssetListQuery, AssetDetailDTO, FilterCountsDTO } from '@/types/asset'

export function listAssets(query: AssetListQuery) {
  const params: Record<string, string | number> = {
    libraryId: query.libraryId,
  }
  if (query.folderId != null) params.folderId = query.folderId
  if (query.page != null) params.page = query.page
  if (query.size != null) params.size = query.size
  if (query.sort) params.sort = query.sort
  if (query.tags && query.tags.length > 0) params.tags = query.tags.join(',')
  if (query.ratingMin != null) params.ratingMin = query.ratingMin
  if (query.quickFilter && query.quickFilter !== 'all') params.quickFilter = query.quickFilter
  if (query.keyword && query.keyword.trim()) params.keyword = query.keyword.trim()
  return http.get<ApiPageResult<AssetListItemDTO>>('/v1/assets', { params })
}

export function getAssetDetail(id: number) {
  return http.get<ApiResult<AssetDetailDTO>>(`/v1/assets/${id}`)
}

/** 快捷筛选各项计数 */
export function getFilterCounts(libraryId: number) {
  return http.get<ApiResult<FilterCountsDTO>>('/v1/assets/filter-counts', { params: { libraryId } })
}

/** 更新素材元数据(title / notes 白名单) */
export function updateAsset(id: number, patch: { title?: string; notes?: string }) {
  return http.patch<ApiResult<AssetDetailDTO>>(`/v1/assets/${id}`, patch)
}

/** 移至回收站(软删) */
export function deleteAsset(id: number) {
  return http.delete<ApiResult<void>>(`/v1/assets/${id}`)
}

export interface BatchOpResult {
  affected: number
  skipped: number
}

/** 批量移至回收站 */
export function batchDeleteAssets(assetIds: number[]) {
  return http.post<ApiResult<BatchOpResult>>('/v1/assets/batch-delete', { assetIds })
}

/** 从回收站恢复单条 */
export function restoreAsset(id: number) {
  return http.post<ApiResult<void>>(`/v1/assets/${id}/restore`)
}

/** 创建素材副本(零拷贝共享文件,返回新素材详情) */
export function duplicateAsset(id: number) {
  return http.post<ApiResult<AssetDetailDTO>>(`/v1/assets/${id}/duplicate`)
}

/** 从回收站批量恢复 */
export function batchRestoreAssets(assetIds: number[]) {
  return http.post<ApiResult<BatchOpResult>>('/v1/assets/batch-restore', { assetIds })
}

/** V29 · 四状态互斥:切换单条 review_status */
export type ReviewStatusManual = 'untagged' | 'not_analyzed' | 'analyzed' | 'highlight'
export function updateReviewStatus(id: number, status: ReviewStatusManual) {
  return http.patch<ApiResult<AssetDetailDTO>>(`/v1/assets/${id}/review-status`, { status })
}

/** V29 · 批量切换 review_status */
export function batchUpdateReviewStatus(assetIds: number[], status: ReviewStatusManual) {
  return http.post<ApiResult<number>>('/v1/assets/batch-review-status', { assetIds, status })
}

/** 永久删除单条(必须先在回收站) */
export function permanentDeleteAsset(id: number) {
  return http.delete<ApiResult<void>>(`/v1/assets/${id}/permanent`)
}

/** 批量永久删除 · 被成品引用的会在 skipped 里上报 */
export function batchPermanentDeleteAssets(assetIds: number[]) {
  return http.post<ApiResult<BatchOpResult>>('/v1/assets/batch-permanent-delete', { assetIds })
}

/** 清空回收站 · libraryId 为 undefined 时清理整个 workspace */
export function emptyTrash(libraryId?: number) {
  const body = libraryId != null ? { libraryId } : {}
  return http.post<ApiResult<BatchOpResult>>('/v1/assets/empty-trash', body)
}

/** 下载次数上报 · 前端 downloadManager fetch 成功后调用 */
export function reportAssetDownload(id: number) {
  return http.post<ApiResult<void>>(`/v1/assets/${id}/download-count`)
}
