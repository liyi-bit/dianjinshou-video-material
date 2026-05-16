package com.reels.module.breakdown.entity;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class BreakdownHotspotTask {
    private Long id;
    private String taskId;
    private Long assetId;
    private Long orgId;
    private Long workspaceId;
    /** pending / running / completed / failed */
    private String status;
    private Integer progress;
    private String progressMessage;
    private String errorMessage;
    private Integer rangeStartMs;
    private Integer rangeEndMs;
    private Long createdBy;
    private OffsetDateTime startedAt;
    private OffsetDateTime finishedAt;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
