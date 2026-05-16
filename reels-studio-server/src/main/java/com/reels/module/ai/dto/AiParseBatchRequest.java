package com.reels.module.ai.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * M1-019 · POST /api/v1/assets/ai-parse/batch 请求体。
 */
@Data
public class AiParseBatchRequest {

    /** 至少 1 个,最多 200 个(防批量炸队)。 */
    @NotEmpty(message = "assetIds 不能为空")
    @Size(max = 200, message = "单次批量最多 200 个 asset")
    private List<Long> assetIds;

    @Pattern(regexp = "P1|P2", message = "level 必须是 P1 或 P2")
    private String level;

    /** M2:视觉引擎 code(可选,为空走默认)。 */
    private String engine;
}
