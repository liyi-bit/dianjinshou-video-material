package com.reels.module.script.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * POST /v1/scripts/from-ai-parse/enqueue 请求体。
 * assetId 可选：null = 纯描述模式（prompt 必填）。
 */
@Data
public class ScriptGenEnqueueRequest {

    /** 可选；null 时走纯描述模式 */
    @Positive
    private Long assetId;

    @Size(max = 100)
    private String scriptName;

    @Size(max = 20)
    private String style;

    /** 目标时长（秒） */
    private Integer targetDuration;

    /** 纯描述模式时必填 */
    @Size(max = 2000)
    private String prompt;

    @AssertTrue(message = "需要提供素材ID或描述文字")
    @JsonIgnore
    public boolean isValid() {
        return assetId != null || (prompt != null && !prompt.isBlank());
    }
}
