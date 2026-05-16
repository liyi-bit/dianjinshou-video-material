package com.reels.module.breakdown.entity;

import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;

@Data
public class BreakdownHotspotComment {
    private Long id;
    private String commentId;
    private String hotspotId;
    private Long assetId;
    private Long orgId;
    private Long workspaceId;
    private String parentId;
    private String content;
    private List<Long> mentions;
    private Long createdBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
