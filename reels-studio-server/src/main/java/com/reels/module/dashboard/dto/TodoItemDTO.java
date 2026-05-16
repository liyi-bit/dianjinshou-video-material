package com.reels.module.dashboard.dto;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * GET /api/v1/dashboard/todos 响应项。
 * id 是复合 "ai-task:{taskCode}" 或 "asset:{id}"。
 */
@Data
public class TodoItemDTO {
    private String id;
    private String source;            // "ai-task" | "asset"
    private String type;              // "ai-task.failed" | "asset.pending_review"
    private String title;
    private String subtitle;          // nullable
    private String link;
    private OffsetDateTime createdAt;
    private String priority;          // "high" | "normal" | "low"
}
