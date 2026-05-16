package com.reels.module.notification.dto;

import lombok.Data;

/**
 * PUT /api/v1/notifications/read-all 响应。
 * affected = 本次真正 UPDATE 的行数(已读行 SQL 层 `WHERE read_at IS NULL` 过滤,不计入)。
 */
@Data
public class MarkAllReadResult {
    private Integer affected;
}
