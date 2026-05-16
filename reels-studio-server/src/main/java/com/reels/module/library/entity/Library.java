package com.reels.module.library.entity;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class Library {
    private Long id;
    private String libraryId;
    private Long orgId;
    private Long workspaceId;
    private String name;
    private String description;
    private Long teamGroupId;
    private String accessType;
    private Long createdBy;
    private String creatorName;
    private Boolean isDeleted;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
