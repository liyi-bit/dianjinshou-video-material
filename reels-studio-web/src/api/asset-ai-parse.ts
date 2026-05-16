import http, { type ApiResult } from './http'

// 调整 4 反转(M1-019/020):上传/URL 导入后只跑 P0,用户必须在详情面板手动触发 P1/P2
// 契约:collab/api-contracts/asset-ai-parse.http(stable 2026-04-11)
// 权限:ai:use(V32 后角色收敛:org_admin / creator / reviewer 均持有)

export type AiParseLevel = 'P0' | 'P1' | 'P2' | 'CAPTURE'
export type AiTaskStatus = 'pending' | 'running' | 'completed' | 'failed' | 'cancelled'

/** M2 · 视觉引擎描述(对应后端 VisionEngineDescriptor) */
export interface AiVisionEngine {
  code: string
  label: string
  provider: 'yunwu' | 'stub'
  model: string
  description: string
  available: boolean
}

export interface AiParseTriggerResult {
  taskId: string
  level: AiParseLevel
  status: 'pending'
}

export interface AiParseBatchResult {
  taskIds: string[]
  queuedAssetIds: number[]
  level: AiParseLevel
  queued: number
  /** 跨租户 / 不存在的 id 被过滤计数 */
  skipped: number
}

/** GET /api/v1/assets/ai-parse/tasks 任务列表项 · F2 · be handoff 2026-04-12 */
export interface AiParseTaskItem {
  taskId: string
  assetId: number
  assetName: string
  thumbnailUrl: string | null
  level: AiParseLevel
  /** M2:视觉引擎 code,可能为 null(历史任务或走默认) */
  engine: string | null
  status: AiTaskStatus
  priority: number
  errorMessage: string | null
  progress: number | null       // 0-100
  progressMessage: string | null // 当前阶段描述
  startedAt: string | null
  finishedAt: string | null
  createdAt: string
  /** 素材格式（mp4/mov 等） */
  format: string | null
  /** 素材时长（秒） */
  duration: number | null
  /** 素材分辨率（1080×1920 等） */
  resolution: string | null
  /** 素材文件大小（字节） */
  fileSize: number | null
  /** P3.6 · 素材原始 URL（CAPTURE 任务用,前端按 host 推断来源徽章） */
  sourceUrl: string | null
  /** SCRIPT_GEN 任务完成后有值，其余任务为 undefined */
  scriptId?: number
}

export interface AiParseTasksResult {
  items: AiParseTaskItem[]
  total: number
  page: number
  pageSize: number
}

export interface AiParseTasksQuery {
  /** 不传 = 默认 pending+running+failed; 'all' = 全量; 'completed' = 已完成; 'pending,running' 等多值逗号分隔 */
  status?: string
  /** P3.6 · level 过滤,'CAPTURE' 只看采集任务,'P1,P2' 只看 AI 解析,不传 = 全部 */
  level?: string
  page?: number
  pageSize?: number
}

/** POST /api/v1/assets/{id}/ai-parse · 单条手动触发 · 默认 P2 深度解析 */
export function triggerAiParse(
  assetId: number,
  level: Exclude<AiParseLevel, 'P0'> = 'P2',
  engine?: string,
) {
  return http.post<ApiResult<AiParseTriggerResult>>(`/v1/assets/${assetId}/ai-parse`, { level, engine })
}

/** POST /api/v1/assets/ai-parse/batch · 批量手动触发 · 跨租户 id 走 skipped 计数,不报错 */
export function triggerAiParseBatch(
  assetIds: number[],
  level: Exclude<AiParseLevel, 'P0'> = 'P2',
  engine?: string,
) {
  return http.post<ApiResult<AiParseBatchResult>>('/v1/assets/ai-parse/batch', { assetIds, level, engine })
}

/** GET /api/v1/assets/ai-parse/engines · M2 · 可用视觉引擎列表 */
export function listAiParseEngines() {
  return http.get<ApiResult<AiVisionEngine[]>>('/v1/assets/ai-parse/engines')
}

/** GET /api/v1/assets/ai-parse/tasks · 任务队列查询 · F2 · be 2026-04-12 */
export function listAiParseTasks(query: AiParseTasksQuery = {}) {
  return http.get<ApiResult<AiParseTasksResult>>('/v1/assets/ai-parse/tasks', { params: query })
}

/** DELETE /api/v1/assets/ai-parse/tasks/{taskId} · 删除解析任务（pending/failed/completed/cancelled 可删） */
export function deleteAiParseTask(taskId: string) {
  return http.delete<ApiResult<void>>(`/v1/assets/ai-parse/tasks/${taskId}`)
}

/** POST /api/v1/assets/ai-parse/tasks/{taskId}/cancel · 取消正在进行的解析任务 */
export function cancelAiParseTask(taskId: string) {
  return http.post<ApiResult<void>>(`/v1/assets/ai-parse/tasks/${taskId}/cancel`)
}

/** DELETE /api/v1/assets/ai-parse/tasks/completed · 一键清除已结束的任务(completed / cancelled / failed) */
export function clearCompletedAiParseTasks() {
  return http.delete<ApiResult<number>>('/v1/assets/ai-parse/tasks/completed')
}
