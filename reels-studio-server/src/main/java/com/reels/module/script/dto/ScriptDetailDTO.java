package com.reels.module.script.dto;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class ScriptDetailDTO {
    private Long id;
    private String scriptId;
    private String title;
    private String status;
    private String category;
    private String templateKey;
    private String currentVersion;

    /** shots 数组 · 从 shots_json 直出,保持嵌套结构完整 */
    private JsonNode shots;

    /** V43 · 分镜预览帧 URL 映射 {shotIndex(string): previewUrl(string)},前端按 shot.index 读取 */
    private JsonNode shotPreviews;

    private Integer shotCount;
    private Integer wordCount;
    private Integer totalDuration;
    private ScriptListItemDTO.CreatorRef createdBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
