import http, { type ApiResult } from './http'

export interface TagPresetDTO {
  id: number
  name: string
  category: string | null
  color: string | null
  sortOrder: number
  usageCount: number
}

/** 列出当前工作区所有预设标签(平铺) */
export function listTags() {
  return http.get<ApiResult<TagPresetDTO[]>>('/v1/tags')
}

/** 列出当前工作区所有预设标签(按 category 分组) */
export function listTagsGrouped() {
  return http.get<ApiResult<Record<string, TagPresetDTO[]>>>('/v1/tags/grouped')
}

/** 创建预设标签 */
export function createTag(payload: { name: string; category?: string; color?: string }) {
  return http.post<ApiResult<TagPresetDTO>>('/v1/tags', payload)
}

/** 更新预设标签 */
export function updateTag(id: number, payload: { name?: string; category?: string; color?: string; sortOrder?: number }) {
  return http.put<ApiResult<TagPresetDTO>>(`/v1/tags/${id}`, payload)
}

/** 删除预设标签 */
export function deleteTag(id: number) {
  return http.delete<ApiResult<null>>(`/v1/tags/${id}`)
}

/** 替换素材标签(覆盖写) */
export function updateAssetTags(assetId: number, tags: string[]) {
  return http.post<ApiResult<string[]>>(`/v1/assets/${assetId}/tags`, { tags })
}

/** 批量追加标签 */
export function batchAddTags(assetIds: number[], tags: string[]) {
  return http.post<ApiResult<number>>('/v1/assets/batch-tag', { assetIds, tags })
}
