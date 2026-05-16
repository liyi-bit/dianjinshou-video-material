package com.reels.module.ai.dto;

import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * M1-019 · POST /api/v1/assets/{id}/ai-parse 请求体。
 * level 缺省为 P2(深度分析)。
 */
@Data
public class AiParseSingleRequest {

    /**
     * 解析级别,只允许 P1 / P2。null 视为 P2。
     * 不走 @NotBlank,允许空(取默认值)。P0 禁止(P0 是上传后自动跑的,不需要手动触发)。
     */
    @Pattern(regexp = "P1|P2", message = "level 必须是 P1 或 P2")
    private String level;

    /**
     * M2:视觉引擎 code,例如 {@code qwen-vl-max-direct} / {@code yunwu-gpt-4o}。
     * 为 null / 空串时走 {@code reels.ai.vision.default-engine}。
     */
    private String engine;
}
