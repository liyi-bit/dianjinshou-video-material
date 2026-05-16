/**
 * 仪表盘类型定义 · TASK-M1-018
 * 契约:collab/api-contracts/dashboard.http(stable 2026-04-11 · BE curl 33/33)
 * BE handoff:2026-04-11-be-to-fe-m1-018-dashboard-ready.md
 */

export type DashboardScope = 'workspace' | 'org'

export interface KpiAssetSection {
  total: number
  addedToday: number
  pendingReview: number
}

export interface KpiAiSection {
  totalAnalyzed: number
  p0Count: number
  p1Count: number
  p2Count: number
  todayTriggered: number
}

export interface KpiScriptSection {
  total: number
  drafts: number
  submitted: number
}

export interface KpiReviewSection {
  pending: number
  approved: number
  rejected: number
}

export interface KpiStorageSection {
  totalBytes: number
  quotaBytes: number | null
  fileCount: number
}

export interface KpiTeamSection {
  memberCount: number
  activeToday: number
}

export interface KpiDTO {
  scope: DashboardScope
  asset: KpiAssetSection
  ai: KpiAiSection
  script: KpiScriptSection
  review: KpiReviewSection
  storage: KpiStorageSection
  team: KpiTeamSection
}

export type TrendMetric = 'asset.added' | 'ai.analyzed' | 'storage.bytes'

export type TrendRange = '7d' | '30d' | '90d'

export type TrendUnit = 'count' | 'bytes'

export interface TrendBucket {
  ts: string
  value: number
}

export interface TrendDTO {
  metric: TrendMetric
  range: TrendRange
  unit: TrendUnit
  startAt: string
  endAt: string
  buckets: TrendBucket[]
}

export interface TrendQuery {
  metric: TrendMetric
  range: TrendRange
  scope?: DashboardScope
}

export type TodoSource = 'ai-task' | 'asset'

export type TodoType = 'ai-task.failed' | 'asset.pending_review'

export type TodoPriority = 'high' | 'normal' | 'low'

export interface TodoItemDTO {
  id: string
  source: TodoSource
  type: TodoType
  title: string
  subtitle: string | null
  link: string
  createdAt: string
  priority: TodoPriority
}

export interface TodosQuery {
  limit?: number
}
