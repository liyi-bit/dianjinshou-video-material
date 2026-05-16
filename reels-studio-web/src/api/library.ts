import http, { type ApiResult } from './http'
import type {
  LibraryDTO,
  LibraryStatsDTO,
  CreateLibraryPayload,
  UpdateLibraryPayload,
} from '@/types/library'

export function listLibraries() {
  return http.get<ApiResult<LibraryDTO[]>>('/v1/libraries')
}

export function createLibrary(payload: CreateLibraryPayload) {
  return http.post<ApiResult<LibraryDTO>>('/v1/libraries', payload)
}

export function getLibrary(id: number) {
  return http.get<ApiResult<LibraryDTO>>(`/v1/libraries/${id}`)
}

export function updateLibrary(id: number, payload: UpdateLibraryPayload) {
  return http.put<ApiResult<LibraryDTO>>(`/v1/libraries/${id}`, payload)
}

export function deleteLibrary(id: number) {
  return http.delete<ApiResult<null>>(`/v1/libraries/${id}`)
}

export function getLibraryStats(id: number) {
  return http.get<ApiResult<LibraryStatsDTO>>(`/v1/libraries/${id}/stats`)
}
