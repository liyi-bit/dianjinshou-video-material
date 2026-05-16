package com.reels.module.settings.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * POST /api/v1/settings/ai-model/speech/test 响应体。
 *
 * <p>ok=true 表示腾讯云 ASR 服务端接受了这对 SecretId/SecretKey(即便业务参数错误也算 OK,
 * 因为我们只关心鉴权);ok=false 表示鉴权失败。</p>
 */
@Data
@AllArgsConstructor
public class SpeechTestResult {
    private boolean ok;
    private String message;
}
