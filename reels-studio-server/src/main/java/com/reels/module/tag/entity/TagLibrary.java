package com.reels.module.tag.entity;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class TagLibrary {
    private Long id;
    private Long orgId;
    private Long workspaceId;
    private String name;
    private String description;
    private Boolean isDeleted;
    private Long createdBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
