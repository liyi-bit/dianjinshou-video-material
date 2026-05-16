package com.reels.module.notification.dto;

import com.reels.module.notification.entity.NotificationPayload;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * GET /api/v1/notifications 响应项。
 *
 * 不暴露 orgId / workspaceId / userId(tenant 信息,fe 用不到)。
 * payload 是反序列化后的 POJO,fe TS 类型可直接映射。
 */
@Data
public class NotificationDTO {
    private Long id;
    private String type;
    private String title;
    private String body;
    private String link;
    private String redirectUri;
    private NotificationPayload payload;
    private OffsetDateTime readAt;      // null = 未读
    private OffsetDateTime createdAt;
}
