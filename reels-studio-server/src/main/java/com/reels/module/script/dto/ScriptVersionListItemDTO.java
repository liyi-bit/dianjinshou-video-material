package com.reels.module.script.dto;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class ScriptVersionListItemDTO {
    private Long id;
    private String version;
    private String source;          // manual | submit
    private String note;
    private Integer shotCount;
    private Integer wordCount;
    private Integer totalDuration;
    private ScriptListItemDTO.CreatorRef createdBy;
    private OffsetDateTime createdAt;
}
