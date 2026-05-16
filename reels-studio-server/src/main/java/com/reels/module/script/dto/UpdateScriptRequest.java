package com.reels.module.script.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * PUT /api/v1/scripts/{id} body · A4 契约形状。
 * shots pass-through JsonNode(允许空数组,字段级 bean validation 由前端 + DB CHECK 兜底)。
 */
@Data
public class UpdateScriptRequest {

    @NotBlank
    @Size(max = 500)
    private String title;

    /** shots 数组 · 允许 null(按空数组处理)或 [] · 元素结构参 script.http 契约 */
    private JsonNode shots;

    /**
     * V43 · 分镜预览帧 URL 映射 {shotIndex(string): previewUrl(string)}。
     * null 表示本次保存不改预览帧(保持库中原值);{} 表示清空;
     * 前端 TipTap 编辑器在 reorder/delete shot 时负责重映射索引后回传。
     */
    private JsonNode shotPreviews;

    @Pattern(regexp = "v\\d+\\.\\d+", message = "version 格式应为 vN.M")
    @Size(max = 20)
    private String version;

    private Boolean autoSave = Boolean.TRUE;

    @Size(max = 50)
    private String category;
}
