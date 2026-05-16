package com.reels.module.script.dto;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class ScriptListItemDTO {
    private Long id;
    private String scriptId;
    private String title;
    private String status;
    private String category;
    private String currentVersion;
    private Integer shotCount;
    private Integer wordCount;
    private Integer totalDuration;
    private CreatorRef createdBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    @Data
    public static class CreatorRef {
        private Long id;
        private String name;
    }
}
