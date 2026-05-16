package com.reels.module.folder.entity;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class Folder {
    private Long id;
    private String folderId;
    private Long orgId;
    private Long workspaceId;
    private Long libraryId;
    private Long parentId;
    private String name;
    private String path;
    private Integer sortOrder;
    private Boolean isDeleted;
    private Long createdBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
