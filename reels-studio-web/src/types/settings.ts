/**
 * 系统设置类型 · TASK-M1-016
 * 契约来源:collab/api-contracts/settings.http(stable 2026-04-11)
 * 后端 handoff:collab/handoff/2026-04-11-be-to-fe-m1-016-settings-ready.md
 *
 * Step 2 更新(契约 draft → stable):
 *   - UpdateWorkspaceSettingsPayload 排除 type(不可改)
 *   - 权限矩阵:system:settings · PUT workspace 用 workspace:manage
 */

// ===== 子页 1. 工作区设置(精简:区域语言 / AI 分析策略 / 功能开关已删除)=====

export interface WorkspaceAutoCleanup {
  enabled: boolean
  retentionDays: number
}

export interface WorkspaceSettings {
  workspaceId: string
  name: string
  description: string | null
  type: 'personal' | 'team'
  autoCleanup: WorkspaceAutoCleanup
  updatedAt: string
}

// PUT 请求:排除 workspaceId / updatedAt(只读)+ type(不可改)
export type UpdateWorkspaceSettingsPayload = Omit<
  WorkspaceSettings,
  'workspaceId' | 'updatedAt' | 'type'
>

// ===== 子页 2. AI 模型设置 =====

export interface SpeechEngineConfig {
  engine: 'tencent-cloud-asr'
  secretId: string  // 脱敏回显：AKIDxx••••last4
  secretKey: string // 脱敏回显：••••••••last4
  available: boolean
}

export interface VisionEngineConfig {
  /** 当前使用的视觉模型名称（云雾中转，自由输入）。 */
  defaultModel: string
  /** 云雾 API Key 是否已配置（不回传明文）。 */
  yunwuApiKeyConfigured: boolean
  /** 云雾网关 base URL。 */
  yunwuBaseUrl: string
  /** 开关:启用管理后台手动配置的 key;false 时使用服务器 env/yml 默认 key。默认 true。 */
  yunwuManualKeyEnabled: boolean
}

export interface TextEngineConfig {
  /** 脚本生成模型名称（云雾中转，自由输入）。 */
  defaultModel: string
}

export interface AiModelSettings {
  speech: SpeechEngineConfig
  vision: VisionEngineConfig
  text: TextEngineConfig
}

export interface UpdateAiModelSettingsPayload {
  speech: {
    secretId: string
    secretKey: string
  }
  vision: {
    defaultModel: string
    yunwuApiKey?: string
    /** null/undefined = 不改;false = 关闭手动 key 回退到 env;true = 启用手动 key */
    yunwuManualKeyEnabled?: boolean
  }
  text?: {
    defaultModel: string
  }
}

export interface SpeechTestResult {
  ok: boolean
  message: string
}

export interface VisionTestResult {
  ok: boolean
  message: string
  latencyMs: number
}

// ===== 子页导航元数据 =====

export interface SettingsSubpage {
  key: string
  label: string
  routePath: string
  enabled: boolean
  deferredReason?: string
}

// ===== 权限矩阵（/settings/permissions 页使用）=====

export interface RolePermissionItem {
  code: string
  label: string
  group: string
}

export interface RolePermissionMatrix {
  roles: string[]
  permissions: RolePermissionItem[]
  matrix: Record<string, string[]>
}
