package com.reels.module.breakdown.dto;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class HotspotTaskVo {
    private String taskId;
    private Long assetId;
    private String status;
    private Integer progress;
    private String progressMessage;
    private String errorMessage;
    private Integer rangeStartMs;
    private Integer rangeEndMs;
    private OffsetDateTime startedAt;
    private OffsetDateTime finishedAt;
    private OffsetDateTime createdAt;
}
