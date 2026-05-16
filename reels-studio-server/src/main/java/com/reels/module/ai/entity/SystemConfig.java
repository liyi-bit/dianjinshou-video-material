package com.reels.module.ai.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * V6 · system_config workspace 级 KV。
 * M1-Sprint3 首用:{@code default-analysis-level}(P0|P1|P2,默认 P1)。
 */
@Data
public class SystemConfig {
    private Long id;
    private Long orgId;
    private Long workspaceId;
    private String configKey;
    private String configValue;
    private Long updatedBy;
    private OffsetDateTime updatedAt;
    private OffsetDateTime createdAt;
}
