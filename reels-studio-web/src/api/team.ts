import http, { type ApiResult, type ApiPageResult } from './http'
import type {
  TeamMemberDTO,
  ListTeamMembersQuery,
  UpdateTeamMemberRolePayload,
  CreateTeamMemberPayload,
  UpdateMemberPasswordPayload,
  UpdateMemberEmailPayload,
  UpdateMemberNotesPayload,
  UserSearchItem,
  AddTeamMemberPayload,
} from '@/types/team'

/**
 * 团队管理 API 客户端
 * 契约：collab/api-contracts/team.http
 *
 * V27 变化：
 *   - 移除 addTeamMember / searchUsers / syncFromFeishu
 *   - 新增 createTeamMember / updateMemberPassword / updateMemberNotes
 */

export function listTeamMembers(query?: ListTeamMembersQuery) {
  return http.get<ApiPageResult<TeamMemberDTO>>('/v1/team/members', {
    params: query,
  })
}

export function updateTeamMemberRole(userId: number, payload: UpdateTeamMemberRolePayload) {
  return http.put<ApiResult<TeamMemberDTO>>(`/v1/team/members/${userId}/role`, payload)
}

export function removeTeamMember(userId: number) {
  return http.delete<ApiResult<null>>(`/v1/team/members/${userId}`)
}

// ===== V27 · 管理员直接新建成员 =====
export function createTeamMember(payload: CreateTeamMemberPayload) {
  return http.post<ApiResult<TeamMemberDTO>>('/v1/team/members/create', payload)
}

// ===== V27 · 重置成员密码 =====
export function updateMemberPassword(userId: number, payload: UpdateMemberPasswordPayload) {
  return http.put<ApiResult<null>>(`/v1/team/members/${userId}/password`, payload)
}

// ===== 管理员修改成员邮箱 =====
export function updateMemberEmail(userId: number, payload: UpdateMemberEmailPayload) {
  return http.put<ApiResult<null>>(`/v1/team/members/${userId}/email`, payload)
}

// ===== V27 · 更新成员备注 =====
export function updateMemberNotes(userId: number, payload: UpdateMemberNotesPayload) {
  return http.put<ApiResult<TeamMemberDTO>>(`/v1/team/members/${userId}/notes`, payload)
}

// ===== 搜索当前 org 的用户（含 alreadyMember 标志）=====
export function searchOrgUsers(keyword: string, limit = 20) {
  return http.get<ApiResult<UserSearchItem[]>>('/v1/users/search', {
    params: { keyword, limit },
  })
}

// ===== 将 org 已有用户添加到当前工作区 =====
export function addTeamMember(payload: AddTeamMemberPayload) {
  return http.post<ApiResult<TeamMemberDTO>>('/v1/team/members', payload)
}
