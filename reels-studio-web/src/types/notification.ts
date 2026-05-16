/**
 * 通知系统类型 · TASK-M1-017
 * 契约来源:collab/api-contracts/notifications.http(draft 2026-04-11)
 *
 * ⚠ draft 契约,字段可能变。变更时先读 notifications.http 最新版再改本文件。
 */

export type NotificationType = 'review' | 'capture' | 'system' | 'mention'

// tab 过滤的扩展类型(含「全部」)
export type NotificationFilterType = NotificationType | 'all'

export const NOTIFICATION_TYPE_LABELS: Record<NotificationFilterType, string> = {
  all: '全部',
  review: '审核',
  capture: '采集',
  system: '系统',
  mention: '提及',
}

export interface NotificationDTO {
  id: number
  type: NotificationType
  title: string
  body: string
  link: string | null
  redirectUri: string | null
  payload: Record<string, unknown> | null
  readAt: string | null
  createdAt: string
}

export interface ListNotificationsQuery {
  page?: number
  size?: number
  type?: NotificationFilterType
  unread?: boolean
}

export interface UnreadCounts {
  total: number
  review: number
  capture: number
  system: number
  mention: number
}

export interface MarkReadAllResult {
  affected: number
}
