package com.reels.module.ai.entity;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class AiParseTask {
    private Long id;
    private String taskId;
    private Long orgId;
    private Long workspaceId;
    private Long assetId;
    /** P0 / P1 / P2(F3 调整 2) */
    private String level;
    /** M2:视觉引擎 code(NULL 走默认)。例如 qwen-vl-max-direct / yunwu-gpt-4o */
    private String engine;
    /** pending / running / completed / failed / cancelled */
    private String status;
    /** 0 最高,9 最低 */
    private Integer priority;
    private String errorMessage;
    private String resultSummary;
    /** 解析进度 0-100 */
    private Integer progress;
    /** 当前阶段描述 */
    private String progressMessage;
    private OffsetDateTime startedAt;
    private OffsetDateTime finishedAt;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    /** 脚本生成任务完成后写入的 script.id，其他 level 为 null */
    private Long scriptId;
    /** 发起任务的用户 ID；Worker 处理时注入 TenantContext.userId() */
    private Long userId;
}
