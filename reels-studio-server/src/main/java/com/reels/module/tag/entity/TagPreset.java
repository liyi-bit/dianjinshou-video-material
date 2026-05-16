package com.reels.module.tag.entity;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class TagPreset {
    private Long id;
    private Long tagLibraryId;
    private Long orgId;
    private Long workspaceId;
    private String name;
    private String category;
    private String color;
    private Integer sortOrder;
    private Integer usageCount;
    private OffsetDateTime createdAt;
}
