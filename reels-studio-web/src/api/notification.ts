import http, { type ApiResult, type ApiPageResult } from './http'
import type {
  NotificationDTO,
  ListNotificationsQuery,
  UnreadCounts,
  MarkReadAllResult,
  NotificationFilterType,
} from '@/types/notification'

/**
 * 通知系统 API 客户端 · TASK-M1-017
 * 契约:collab/api-contracts/notifications.http(draft 2026-04-11)
 *
 * ⚠ Step 1 仅做骨架。Step 2 NotificationPanel 接入后轮询 unread-count 顶栏 badge。
 */

export function listNotifications(query?: ListNotificationsQuery) {
  return http.get<ApiPageResult<NotificationDTO>>('/v1/notifications', {
    params: query,
  })
}

export function getUnreadCount() {
  return http.get<ApiResult<UnreadCounts>>('/v1/notifications/unread-count')
}

export function markRead(id: number) {
  return http.put<ApiResult<NotificationDTO>>(`/v1/notifications/${id}/read`)
}

export function markAllRead(type?: NotificationFilterType) {
  return http.put<ApiResult<MarkReadAllResult>>(
    '/v1/notifications/read-all',
    null,
    { params: type && type !== 'all' ? { type } : undefined },
  )
}

export function clearAll(type?: NotificationFilterType) {
  return http.delete<ApiResult<MarkReadAllResult>>(
    '/v1/notifications',
    { params: type && type !== 'all' ? { type } : undefined },
  )
}
