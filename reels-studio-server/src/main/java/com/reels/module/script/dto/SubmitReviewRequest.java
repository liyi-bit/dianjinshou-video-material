package com.reels.module.script.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * POST /api/v1/scripts/{id}/submit-review body · A5 契约形状。
 * M2-002 部分实装 · reviewerId / urgency / note / notifyViaFeishu 字段接收但 ignored(留 M2-007)。
 * version 字段若提供作为 script_version 版本名,否则沿用 script.current_version。
 */
@Data
public class SubmitReviewRequest {
    private Long reviewerId;

    @Pattern(regexp = "low|normal|high", message = "urgency 非法")
    private String urgency;

    @Size(max = 500)
    private String note;

    private Boolean notifyViaFeishu;

    @Pattern(regexp = "v\\d+\\.\\d+", message = "version 格式应为 vN.M")
    @Size(max = 20)
    private String version;
}
