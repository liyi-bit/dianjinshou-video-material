import http, { type ApiResult } from './http'
import type {
  KpiDTO,
  DashboardScope,
  TrendDTO,
  TrendQuery,
  TodoItemDTO,
  TodosQuery,
} from '@/types/dashboard'

/**
 * 仪表盘 API 客户端 · TASK-M1-018
 * 契约:collab/api-contracts/dashboard.http(stable 2026-04-11 · BE curl 33/33)
 * BE handoff:2026-04-11-be-to-fe-m1-018-dashboard-ready.md
 */

export function getKpi(scope: DashboardScope = 'workspace') {
  return http.get<ApiResult<KpiDTO>>('/v1/dashboard/kpi', {
    params: { scope },
  })
}

export function getTrend(query: TrendQuery) {
  return http.get<ApiResult<TrendDTO>>('/v1/dashboard/trend', {
    params: query,
  })
}

export function getTodos(query?: TodosQuery) {
  return http.get<ApiResult<TodoItemDTO[]>>('/v1/dashboard/todos', {
    params: query,
  })
}
