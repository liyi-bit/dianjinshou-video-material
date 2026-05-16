package com.reels.module.notification.dto;

import lombok.Data;

/**
 * GET /api/v1/notifications/unread-count 响应。
 * 一条 SQL(GROUP BY type)聚合得到。
 */
@Data
public class UnreadCountDTO {
    private Long total;
    private Long review;
    private Long capture;
    private Long system;
    private Long mention;
}
