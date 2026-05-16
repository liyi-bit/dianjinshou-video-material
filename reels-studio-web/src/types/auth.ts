export type WorkspaceRole = 'org_admin' | 'creator' | 'reviewer'

export interface UserDTO {
  id: number
  userId: string
  email: string
  displayName: string
  avatarUrl: string | null
  isSuperAdmin: boolean
}

export type WorkspaceType = 'personal' | 'team'

export interface WorkspaceStats {
  assetCount: number
  scriptCount: number
  finalCount: number
}

export interface WorkspaceDTO {
  id: number
  workspaceId: string
  name: string
  description: string | null
  orgId: number
  orgCode: string
  orgName: string
  type: WorkspaceType
  myRole: WorkspaceRole
  /** @deprecated 后端已迁移到 myRole,本字段保留兼容,新代码请用 myRole */
  role: WorkspaceRole
  lastAccessedAt: string | null
  memberCount: number
  stats: WorkspaceStats
}

export interface LoginRequest {
  email: string
  password: string
  /** 勾选「记住我」:当次 token 有效期 30 天(默认 7 天) */
  rememberMe?: boolean
  redirectUri?: string
}

export interface LoginResponse {
  token: string
  expiresIn: number
  /** M1 阶段恒为 null,真 OAuth2 refresh token 推迟到 M1-Sprint5+;续期请走 POST /v1/auth/refresh */
  refreshToken: string | null
  user: UserDTO
  workspaces: WorkspaceDTO[]
  redirectUri: string | null
}

export interface SwitchWorkspaceResponse {
  token: string
  workspace: WorkspaceDTO
}
