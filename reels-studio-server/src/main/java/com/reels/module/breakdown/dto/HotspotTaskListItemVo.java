package com.reels.module.breakdown.dto;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * V28 · 任务中心 hotspot 任务列表项。
 * 与 AiParseTaskListItemDTO 字段对齐,前端可在同一弹窗内复用展示。
 */
@Data
public class HotspotTaskListItemVo {
    private String taskId;
    private Long assetId;
    private String assetName;
    private String thumbnailUrl;
    private String format;
    private Integer duration;
    private String resolution;
    private Long fileSize;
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
