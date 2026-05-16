package com.reels.module.settings.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * POST /api/v1/settings/ai-model/speech/test 请求体。
 *
 * <p>允许用户在不保存的情况下先测腾讯云 ASR 凭证是否有效。</p>
 */
@Data
public class SpeechTestRequest {
    @NotBlank(message = "SecretId 不能为空")
    private String secretId;
    @NotBlank(message = "SecretKey 不能为空")
    private String secretKey;
}
