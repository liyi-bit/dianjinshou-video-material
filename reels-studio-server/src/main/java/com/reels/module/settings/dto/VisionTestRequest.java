package com.reels.module.settings.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * POST /api/v1/settings/ai-model/vision/test 和 /text/test 请求体。
 *
 * <p>除模型名外,允许带入页面未保存的云雾 API Key / 启用开关,
 * 实现"改什么测什么"的实时联动。字段不传则回退到 DB 保存值。</p>
 */
@Data
public class VisionTestRequest {
    @NotBlank(message = "模型名不能为空")
    private String model;

    /** 可选:页面当前输入的云雾 API Key。空/未传/全脱敏 = 回退到 DB 保存值。 */
    private String yunwuApiKey;

    /** 可选:页面当前"启用手动 Key"开关状态。null = 回退到 DB 保存值。 */
    private Boolean yunwuManualKeyEnabled;
}
