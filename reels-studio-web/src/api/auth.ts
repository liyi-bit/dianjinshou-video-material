import http, { type ApiResult } from './http'
import type {
  LoginRequest,
  LoginResponse,
  SwitchWorkspaceResponse,
  WorkspaceDTO,
} from '@/types/auth'

export function login(payload: LoginRequest) {
  return http.post<ApiResult<LoginResponse>>('/v1/auth/login', payload)
}

export function logout() {
  return http.post<ApiResult<null>>('/v1/auth/logout')
}

export function refreshToken() {
  return http.post<ApiResult<{ token: string }>>('/v1/auth/refresh')
}

export function listWorkspaces() {
  return http.get<ApiResult<WorkspaceDTO[]>>('/v1/workspaces')
}

export function switchWorkspace(workspaceId: number) {
  return http.post<ApiResult<SwitchWorkspaceResponse>>('/v1/auth/switch-workspace', { workspaceId })
}

export function changePassword(payload: { currentPassword: string; newPassword: string }) {
  return http.post<ApiResult<null>>('/v1/auth/profile/password', payload)
}
