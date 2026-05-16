package com.reels.module.script.dto;

import lombok.Data;

import java.time.OffsetDateTime;

/** PUT /scripts/{id} 响应 · A4 契约形状。 */
@Data
public class SaveResponseDTO {
    private Long id;
    private String scriptId;
    private String version;
    private OffsetDateTime savedAt;
    private Integer wordCount;
    private Integer shotCount;
    private Integer totalDuration;
}
