package com.reels.module.ai.dto;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * M2-Sprint3(F2 qa→be)· AI 任务队列 list item。
 */
@Data
public class AiParseTaskListItemDTO {
    private Long id;
    private String taskId;
    private Long assetId;
    private String assetName;
    private String thumbnailUrl;  // presigned · TTL 600s
    private String level;
    /** M2:视觉引擎 code,可能为 null */
    private String engine;
    private String status;
    private Integer priority;
    private String errorMessage;
    private Integer progress;        // 0-100
    private String progressMessage;  // 当前阶段描述
    private OffsetDateTime startedAt;
    private OffsetDateTime finishedAt;
    private OffsetDateTime createdAt;
    /** 素材格式（mp4/mov 等） */
    private String format;
    /** 素材时长（秒） */
    private Double duration;
    /** 素材分辨率（1080×1920 等） */
    private String resolution;
    /** 素材文件大小（字节） */
    private Long fileSize;
    /** 素材原始 URL(CAPTURE 任务用,前端按 host 推断来源徽章) */
    private String sourceUrl;
    /** SCRIPT_GEN 任务完成后有值 */
    private Long scriptId;
}
