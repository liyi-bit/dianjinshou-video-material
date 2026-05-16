/**
 * 团队管理类型 · V27 改版
 * 契约：collab/api-contracts/team.http
 *
 * V27 变化：
 *   - TeamMemberDTO 加 notes 字段（工作区级备注）
 *   - 新增 CreateTeamMemberPayload / UpdateMemberPasswordPayload / UpdateMemberNotesPayload
 *   - 移除 UserSearchItemDTO / SearchUsersQuery（不再走"搜索已有用户"流程）
 *   - 移除 FeishuSyncPayload / FeishuSyncResult（飞书同步前端已隐藏）
 */

import type { WorkspaceRole } from './auth'

export type TeamRole = WorkspaceRole

// 不含 org_admin · 只能通过修改角色授予
export type AssignableTeamRole = Exclude<TeamRole, 'org_admin'>

// TYPE-003 修正:V32 已把角色收敛为 3 个,旧 ws_admin/editor/operator
// 在 ck_uwr_role CHECK 里已删,提交这些值会被 DB 23514 拒绝。
export const ROLE_LABELS: Record<TeamRole, string> = {
  org_admin: '组织管理员',
  creator:   '创作者',
  reviewer:  '审核员',
}

export const ROLE_ORDER: TeamRole[] = ['org_admin', 'creator', 'reviewer']

export interface TeamMemberDTO {
  id: number
  userId: number
  userCode: string
  displayName: string
  email: string
  avatarUrl: string | null
  role: TeamRole
  roleLabel: string
  joinedAt: string
  lastAccessedAt: string | null
  isSelf: boolean
  notes: string | null
}

export interface ListTeamMembersQuery {
  page?: number
  size?: number
  keyword?: string
  role?: TeamRole
}

export interface UpdateTeamMemberRolePayload {
  role: TeamRole
}

// ===== V27 新增 =====
export interface CreateTeamMemberPayload {
  email: string
  displayName: string
  password: string
  role: AssignableTeamRole
  notes?: string
}

export interface UpdateMemberPasswordPayload {
  newPassword: string
}

export interface UpdateMemberEmailPayload {
  email: string
}

export interface UpdateMemberNotesPayload {
  notes: string
}

// ===== 从组织成员中添加 =====
export interface UserSearchItem {
  id: number
  userCode: string
  displayName: string
  email: string
  avatarUrl: string | null
  alreadyMember: boolean
}

export interface AddTeamMemberPayload {
  userId: number
  role: AssignableTeamRole
}
