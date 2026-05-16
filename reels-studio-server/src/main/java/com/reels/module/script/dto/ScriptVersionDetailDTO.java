package com.reels.module.script.dto;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * M2-005 · GET /api/v1/scripts/{id}/versions/{versionId} 响应体。
 *
 * 继承版本列表 DTO 全字段 + shots(含 voiceover/visual/notes/params 的完整分镜数组),
 * 前端用于只读预览 + 「恢复到此版本」操作。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ScriptVersionDetailDTO extends ScriptVersionListItemDTO {

    /**
     * 该版本的分镜数组(与 ScriptDetailDTO.shots 同结构),
     * 反序列化自 script_version.shots_json。
     */
    private JsonNode shots;
}
