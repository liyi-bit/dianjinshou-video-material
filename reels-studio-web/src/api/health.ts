import http, { type ApiResult } from './http'

export interface HealthStatus {
  status: string
  [key: string]: unknown
}

export function fetchHealth() {
  return http.get<ApiResult<HealthStatus>>('/health')
}
