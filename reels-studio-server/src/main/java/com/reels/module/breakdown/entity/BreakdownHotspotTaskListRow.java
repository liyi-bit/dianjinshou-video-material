package com.reels.module.breakdown.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * V28 · 任务中心 hotspot 列表行(LEFT JOIN asset 拿展示字段)。
 */
@Data
public class BreakdownHotspotTaskListRow {
    private Long id;
    private String taskId;
    private Long assetId;
    private String assetName;
    private String assetThumbnailUrl;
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
