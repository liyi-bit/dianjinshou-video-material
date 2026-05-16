import http, { type ApiResult } from './http'
import type { WorkspaceDTO } from '@/types/auth'

export interface CreateWorkspacePayload {
  name: string
  description?: string
  type?: 'team' | 'personal'
}

export function createWorkspace(payload: CreateWorkspacePayload) {
  return http.post<ApiResult<WorkspaceDTO>>('/v1/workspaces', payload)
}

export function deleteWorkspace(workspaceId: number) {
  return http.delete<ApiResult<null>>(`/v1/workspaces/${workspaceId}`)
}
