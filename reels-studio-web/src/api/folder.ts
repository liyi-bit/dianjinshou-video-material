import http, { type ApiResult } from './http'
import type {
  FolderDTO,
  FolderTreeNodeDTO,
  CreateFolderPayload,
  UpdateFolderPayload,
} from '@/types/library'

export function createFolder(payload: CreateFolderPayload) {
  return http.post<ApiResult<FolderDTO>>('/v1/folders', payload)
}

export function updateFolder(id: number, payload: UpdateFolderPayload) {
  return http.put<ApiResult<FolderDTO>>(`/v1/folders/${id}`, payload)
}

export function deleteFolder(id: number) {
  return http.delete<ApiResult<null>>(`/v1/folders/${id}`)
}

export function getFolderTree(libraryId: number) {
  return http.get<ApiResult<FolderTreeNodeDTO[]>>('/v1/folders/tree', {
    params: { libraryId },
  })
}

export interface MoveAssetsPayload {
  assetIds: number[]
  /** null 表示移到根(素材库顶层,folder_id = NULL) */
  targetFolderId: number | null
  libraryId: number
}

export function moveAssetsToFolder(payload: MoveAssetsPayload) {
  return http.post<ApiResult<number>>('/v1/folders/move-assets', payload)
}
