/**
 * 脚本模块 API 客户端 · TASK-M2-003
 * 契约:collab/api-contracts/script.http(stable 2026-04-11)
 * BE handoff:2026-04-11-be-to-fe-m2-002-script-crud-ready.md
 *
 * 8 端点:
 *   GET    /v1/scripts              列表(分页+筛选)
 *   POST   /v1/scripts              新建空白脚本
 *   POST   /v1/scripts/from-template  基于模板新建
 *   GET    /v1/scripts/{id}         详情(含 shots)
 *   PUT    /v1/scripts/{id}         保存(autoSave 控制是否写快照)
 *   DELETE /v1/scripts/{id}         软删(draft/rejected 允许)
 *   GET    /v1/scripts/{id}/versions  版本历史列表
 *   POST   /v1/scripts/{id}/submit-review  提交审核(M2-002 部分实装)
 */
import http, { type ApiResult, type ApiPageResult } from './http'
import type {
  ScriptListItemDTO,
  ScriptDetailDTO,
  ScriptVersionListItemDTO,
  ScriptVersionDetailDTO,
  SaveResponseDTO,
  SubmitReviewResponseDTO,
  ListScriptsQuery,
  CreateScriptRequest,
  FromTemplateRequest,
  UpdateScriptRequest,
  SubmitReviewRequest,
  ScriptDraftGenerateRequest,
} from '@/types/script'

export function listScripts(query?: ListScriptsQuery) {
  return http.get<ApiPageResult<ScriptListItemDTO>>('/v1/scripts', { params: query })
}

export function createScript(payload: CreateScriptRequest) {
  return http.post<ApiResult<ScriptDetailDTO>>('/v1/scripts', payload)
}

export function createScriptFromTemplate(payload: FromTemplateRequest) {
  return http.post<ApiResult<ScriptDetailDTO>>('/v1/scripts/from-template', payload)
}

export function getScript(id: number) {
  return http.get<ApiResult<ScriptDetailDTO>>(`/v1/scripts/${id}`)
}

export function updateScript(id: number, payload: UpdateScriptRequest) {
  return http.put<ApiResult<SaveResponseDTO>>(`/v1/scripts/${id}`, payload)
}

export function deleteScript(id: number) {
  return http.delete<ApiResult<{ id: number; scriptId: string; deletedAt: string }>>(
    `/v1/scripts/${id}`,
  )
}

export function getScriptVersions(id: number) {
  return http.get<ApiResult<ScriptVersionListItemDTO[]>>(`/v1/scripts/${id}/versions`)
}

/** M2-005 · 单条版本详情(含 shots 数组,供只读预览 + 恢复) */
export function getScriptVersion(scriptId: number, versionId: number) {
  return http.get<ApiResult<ScriptVersionDetailDTO>>(`/v1/scripts/${scriptId}/versions/${versionId}`)
}

export function submitScriptReview(id: number, payload?: SubmitReviewRequest) {
  return http.post<ApiResult<SubmitReviewResponseDTO>>(`/v1/scripts/${id}/submit-review`, payload)
}

/**
 * M3 · 从 AI 解析结果生成脚本草稿
 * 单素材必须至少有一项上下文(口播稿/视觉解析/爆点)。
 * - 422001 素材无可用上下文
 * - 500008 模型返回解析失败
 * - 504001 模型超时
 * - 501002 多素材暂未支持
 */
export function generateScriptFromAiParse(payload: ScriptDraftGenerateRequest) {
  // AI 生成脚本调用大模型，耗时可能超过 60s，单独放宽超时到 90s
  return http.post<ApiResult<ScriptDetailDTO>>('/v1/scripts/from-ai-parse', payload, { timeout: 90000 })
}

export interface ScriptGenPreflight {
  hasSrt: boolean
  hasVision: boolean
  hasHotspots: boolean
}

/**
 * M3 · 脚本生成预检
 * 查单条素材是否有可用的 AI 上下文数据,用于 AiGenerateScriptDialog 顶部 chips 展示。
 */
export function scriptGenPreflight(assetId: number) {
  return http.get<ApiResult<ScriptGenPreflight>>(`/v1/scripts/from-ai-parse/preflight/${assetId}`)
}

export interface ScriptGenEnqueueRequest {
  assetId?: number
  scriptName?: string
  style?: string
  targetDuration?: number
  prompt?: string
}

export interface ScriptGenEnqueueResponse {
  taskId: string
  id: number
}

/**
 * M3 异步化 · 将 AI 脚本生成投入任务队列，立即返回 taskId。
 * Worker 完成后推站内通知。
 */
export function enqueueScriptGen(payload: ScriptGenEnqueueRequest) {
  return http.post<ApiResult<ScriptGenEnqueueResponse>>(
    '/v1/scripts/from-ai-parse/enqueue',
    payload,
  )
}

// ─── V43 · 分镜预览帧 ────────────────────────────────────────────────────

/** 返回最新的完整 {shotIndex: url} 映射 */
export type ShotPreviewsMap = Record<string, string>

/** V43 · 上传分镜预览帧(JPG / PNG / WebP,≤5MB) */
export function uploadShotPreview(scriptId: number, shotIndex: number, file: File) {
  const form = new FormData()
  form.append('file', file)
  return http.post<ApiResult<ShotPreviewsMap>>(
    `/v1/scripts/${scriptId}/shots/${shotIndex}/preview-frame`,
    form,
    { headers: { 'Content-Type': 'multipart/form-data' }, timeout: 60000 },
  )
}

/** V43 · 从关联素材 FFmpeg 自动抽帧(range 起点),没关联素材返回 400035 */
export function extractShotPreview(scriptId: number, shotIndex: number) {
  return http.post<ApiResult<ShotPreviewsMap>>(
    `/v1/scripts/${scriptId}/shots/${shotIndex}/preview-frame/extract`,
    undefined,
    { timeout: 60000 },
  )
}

/** V43 · 清除分镜预览帧 */
export function deleteShotPreview(scriptId: number, shotIndex: number) {
  return http.delete<ApiResult<ShotPreviewsMap>>(
    `/v1/scripts/${scriptId}/shots/${shotIndex}/preview-frame`,
  )
}
