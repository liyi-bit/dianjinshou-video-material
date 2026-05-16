import http, { type ApiResult } from './http'
import type {
  WorkspaceSettings,
  UpdateWorkspaceSettingsPayload,
  AiModelSettings,
  UpdateAiModelSettingsPayload,
  SpeechTestResult,
  VisionTestResult,
  RolePermissionMatrix,
} from '@/types/settings'

/**
 * 系统设置 API 客户端 · TASK-M1-016
 * 契约:collab/api-contracts/settings.http(draft 2026-04-11)
 *
 * ⚠ 本模块函数 M1-Sprint4 Step 1 阶段仅做类型骨架,组件尚未调用。
 * Step 2 待 be ack draft 稳定后接入 WorkspacePanel / StoragePanel。
 */

// ===== 子页 1. 工作区设置 =====

export function getWorkspaceSettings() {
  return http.get<ApiResult<WorkspaceSettings>>('/v1/settings/workspace')
}

export function updateWorkspaceSettings(payload: UpdateWorkspaceSettingsPayload) {
  return http.put<ApiResult<WorkspaceSettings>>('/v1/settings/workspace', payload)
}

// ===== 子页 2. AI 模型设置 =====

export function getAiModelSettings() {
  return http.get<ApiResult<AiModelSettings>>('/v1/settings/ai-model')
}

export function updateAiModelSettings(payload: UpdateAiModelSettingsPayload) {
  return http.put<ApiResult<AiModelSettings>>('/v1/settings/ai-model', payload)
}

export function testSpeechEngine(payload: { secretId: string; secretKey: string }) {
  return http.post<ApiResult<SpeechTestResult>>('/v1/settings/ai-model/speech/test', payload)
}

/** yunwuApiKey/yunwuManualKeyEnabled 可选:带入页面未保存值用于实时测试,留空则用 DB 保存值。 */
export function testVisionEngine(payload: {
  model: string
  yunwuApiKey?: string
  yunwuManualKeyEnabled?: boolean
}) {
  return http.post<ApiResult<VisionTestResult>>('/v1/settings/ai-model/vision/test', payload)
}

export function testTextEngine(payload: {
  model: string
  yunwuApiKey?: string
  yunwuManualKeyEnabled?: boolean
}) {
  return http.post<ApiResult<VisionTestResult>>('/v1/settings/ai-model/text/test', payload)
}

/**
 * 测试云雾 API Key 连通性(调用 GET /models 端点,不消耗 tokens)。
 * 可带页面未保存值实时测;留空 = 按 DB 保存值测。
 */
export function testYunwuConnectivity(payload?: {
  yunwuApiKey?: string
  yunwuManualKeyEnabled?: boolean
}) {
  return http.post<ApiResult<VisionTestResult>>('/v1/settings/ai-model/yunwu/test', payload ?? {})
}

// ===== 权限矩阵 =====

export function getRolePermissions() {
  return http.get<ApiResult<RolePermissionMatrix>>('/v1/settings/role-permissions')
}
