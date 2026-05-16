package com.reels.module.notification.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * notification 表行映射。payload 走 ::text cast 读为 String,service 层反序列化。
 * workspace_id 可空:NULL = 组织级全局通知(所有 workspace 下 user 都能看)。
 */
@Data
public class NotificationRow {
    private Long id;
    private Long orgId;
    private Long workspaceId;
    private Long userId;
    private String type;            // 'review' | 'capture' | 'system' | 'mention'
    private String title;
    private String body;
    private String link;
    private String redirectUri;
    private String payloadJson;     // payload::text
    private OffsetDateTime readAt;  // NULL = 未读
    private OffsetDateTime createdAt;
}
