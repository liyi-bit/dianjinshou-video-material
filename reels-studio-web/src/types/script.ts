/**
 * 脚本模块类型 · TASK-M2-003
 * 契约来源:collab/api-contracts/script.http(stable 2026-04-11 · curl 76/76)
 * 后端 handoff:2026-04-11-be-to-fe-m2-002-script-crud-ready.md
 *
 * 状态机(改造 9):
 *   draft → pending_review → in_review → approved | conditional | rejected
 *   rejected/conditional 可重新提交(M2-007 补)
 */

// ===== 状态 =====
export type ScriptStatus =
  | 'draft'
  | 'pending_review'
  | 'in_review'
  | 'approved'
  | 'conditional'
  | 'rejected'

// ===== 模板键 =====
export type ScriptTemplateKey = 'koubo_3shot' | 'tandian_5shot' | 'ceping_4shot'

// ===== 分镜参数 =====
export interface ShotParams {
  duration: number
  scene: string
  camera: string
  sfx: string
  props: string
}

export interface AssetRef {
  assetId: string
  range: string
  label: string
  /**
   * 以下三项仅作为 TipTap AssetRef 渲染的快照(缩略图/时长/格式),
   * 跟 shots_json 一起 round-trip,避免刷新后丢失缩略图。
   * 后端不使用这些字段,仅作为 JSONB 透传存储。
   */
  thumbnailUrl?: string | null
  duration?: number | null
  format?: string | null
}

export interface Shot {
  index: number
  title?: string
  timeRange?: string
  visual: string
  voiceover: string
  notes?: string
  params: ShotParams
  assetRefs: AssetRef[]
}

// ===== DTO =====
export interface ScriptListItemDTO {
  id: number
  scriptId: string
  title: string
  status: ScriptStatus
  category: string | null
  currentVersion: string
  shotCount: number
  wordCount: number
  totalDuration: number
  createdBy: { id: number; name: string }
  createdAt: string
  updatedAt: string
}

export interface ScriptDetailDTO extends ScriptListItemDTO {
  templateKey: string | null
  shots: Shot[]
  /**
   * V43 · 分镜预览帧 URL 映射 {shotIndex(string): previewUrl(string)}
   * 与 shots 解耦存储;版本回滚时不保留。
   */
  shotPreviews?: Record<string, string>
}

export interface ScriptVersionListItemDTO {
  id: number
  version: string
  source: 'manual' | 'submit'
  note: string | null
  shotCount: number
  wordCount: number
  totalDuration: number
  createdBy: { id: number; name: string }
  createdAt: string
}

/** M2-005 · GET /scripts/{id}/versions/{versionId} 响应 */
export interface ScriptVersionDetailDTO extends ScriptVersionListItemDTO {
  shots: Shot[]
}

export interface SaveResponseDTO {
  id: number
  scriptId: string
  version: string
  savedAt: string
  wordCount: number
  shotCount: number
  totalDuration: number
}

export interface SubmitReviewResponseDTO {
  id: number
  scriptId: string
  status: 'pending_review'
  version: string
  submittedAt: string
  reviewId: null
}

// ===== 请求体 =====
export interface ListScriptsQuery {
  status?: ScriptStatus
  creatorId?: number
  category?: string
  keyword?: string
  createdAfter?: string
  createdBefore?: string
  page?: number
  size?: number
  sort?: string
}

export interface CreateScriptRequest {
  title: string
  category?: string
}

export interface FromTemplateRequest {
  templateKey: ScriptTemplateKey
  title: string
  category?: string
}

export interface UpdateScriptRequest {
  title: string
  shots: Shot[]
  version?: string
  autoSave?: boolean
  category?: string
  /**
   * V43 · 同步保存预览帧映射;null/undefined 表示不动原值,{} 表示清空。
   * 前端在 shot reorder/delete 后负责重新计算映射。
   */
  shotPreviews?: Record<string, string>
}

/**
 * M3 前置占位 · 从 AI 解析结果生成脚本草稿
 *
 * 后端契约：POST /api/v1/scripts/from-ai-parse
 * 本期后端返回 501001 (SCRIPT_AI_GEN_NOT_ENABLED)，前端展示"即将上线"提示。
 *
 * 字段语义固定，M3 实装时前端零改动。
 */
export type ScriptDraftSourceType = 'single_asset' | 'multi_asset' | 'folder'
export type ScriptDraftStyle = '口播' | '探店' | '测评' | '自由'

export interface ScriptDraftGenerateRequest {
  sourceType: ScriptDraftSourceType
  assetIds: string[]
  templateKey?: ScriptTemplateKey
  targetDuration?: number
  style?: ScriptDraftStyle
  prompt?: string
  dryRun?: boolean
}

export interface SubmitReviewRequest {
  reviewerId?: number
  urgency?: 'low' | 'normal' | 'high'
  note?: string
  notifyViaFeishu?: boolean
  version?: string
}

// ===== 本地辅助常量 =====
export const STATUS_LABELS: Record<ScriptStatus, string> = {
  draft: '草稿',
  pending_review: '待审核',
  in_review: '审核中',
  approved: '已通过',
  conditional: '有条件',
  rejected: '需修改',
}

export const TEMPLATE_LABELS: Record<ScriptTemplateKey, string> = {
  koubo_3shot: '口播 3 分镜',
  tandian_5shot: '探店 5 分镜',
  ceping_4shot: '产品测评 4 分镜',
}

export const TEMPLATE_DESCRIPTIONS: Record<ScriptTemplateKey, string> = {
  koubo_3shot: '开场钩子 / 主体内容 / 结尾号召',
  tandian_5shot: '门店外观 / 入店体验 / 特色菜品 / 用餐感受 / 总结推荐',
  ceping_4shot: '产品外观 / 功能演示 / 对比测评 / 购买建议',
}
