package com.reels.module.dashboard.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * M1-018 todos mapper 的共用行形状。
 * ai-task.failed 填 taskId + errorMessage;asset.pending_review 两者都 null。
 */
@Data
public class TodoItemRow {
    private String taskId;
    private Long assetDbId;
    private String assetTitle;
    private String errorMessage;
    private OffsetDateTime createdAt;
}
