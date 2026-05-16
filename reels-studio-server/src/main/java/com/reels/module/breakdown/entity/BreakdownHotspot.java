package com.reels.module.breakdown.entity;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class BreakdownHotspot {
    private Long id;
    private String hotspotId;
    private Long assetId;
    private Long orgId;
    private Long workspaceId;

    private Integer startMs;
    private Integer endMs;

    private String title;
    private String category;

    private String productDisplay;
    private String keyElements;
    private String contentStrategy;
    private String productionSkill;
    private String hotspotRelation;

    private String[] tags;

    private Integer score;
    private String source;
    private String taskId;
    private Long createdBy;
    private OffsetDateTime createdAt;
}
