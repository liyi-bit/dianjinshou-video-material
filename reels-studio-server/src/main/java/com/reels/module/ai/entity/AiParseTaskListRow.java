package com.reels.module.ai.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * M2-Sprint3(F2 qa→be)· AI 任务队列查询 API 的行视图。
 * 相比 {@link AiParseTask} 多 assetName / assetThumbnailUrl 两个 JOIN 字段。
 */
@Data
public class AiParseTaskListRow {
    private Long id;
    private String taskId;
    private Long orgId;
    private Long workspaceId;
    private Long assetId;
    private String level;
    /** M2:视觉引擎 code */
    private String engine;
    private String status;
    private Integer priority;
    private String errorMessage;
    private String resultSummary;
    private Integer progress;
    private String progressMessage;
    private OffsetDateTime startedAt;
    private OffsetDateTime finishedAt;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    /** JOIN asset.title */
    private String assetName;
    /** JOIN asset.thumbnail_url · service 层会 presign */
    private String assetThumbnailUrl;
    /** JOIN asset.format · 原型图"文件类型"列 */
    private String assetFormat;
    /** JOIN asset.duration · 原型图"时长/尺寸"列 */
    private Double assetDuration;
    /** JOIN asset.resolution · 原型图"时长/尺寸"列 */
    private String assetResolution;
    /** JOIN asset.file_size · 原型图"文件大小"列 */
    private Long assetFileSize;
    /** JOIN asset.source_url · CAPTURE 任务用来推断来源(douyin/xhs/...) */
    private String assetSourceUrl;
    /** SCRIPT_GEN 任务完成后有值，供前端跳转到脚本详情/列表 */
    private Long scriptId;
}
