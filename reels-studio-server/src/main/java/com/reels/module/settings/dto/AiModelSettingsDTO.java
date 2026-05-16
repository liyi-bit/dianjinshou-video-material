package com.reels.module.settings.dto;

import lombok.Data;

/**
 * GET /api/v1/settings/ai-model 响应体。
 *
 * <p>语音：腾讯云 ASR，SecretId/Key 脱敏回显。
 * 视觉：自由模型名称（通过云雾 yunwu.ai 中转），API Key 仅返回是否已配置。</p>
 */
@Data
public class AiModelSettingsDTO {
    private SpeechDTO speech;
    private VisionDTO vision;
    private TextDTO text;

    @Data
    public static class SpeechDTO {
        /** 固定 "tencent-cloud-asr"。 */
        private String engine;
        /** 脱敏后的 SecretId，例如 AKIDxxx...abcd。 */
        private String secretId;
        /** 脱敏后的 SecretKey，全部打码 + 后 4 位。 */
        private String secretKey;
        /** 是否已配（两个字段都非空即 true）。 */
        private boolean available;
    }

    @Data
    public static class VisionDTO {
        /** 当前使用的视觉模型名称（自由输入，云雾中转）。 */
        private String defaultModel;
        /** 云雾 API Key 是否已配置（不回传明文）。 */
        private boolean yunwuApiKeyConfigured;
        /** 云雾网关 base URL（供前端展示）。 */
        private String yunwuBaseUrl;
        /** 开关:启用管理后台手动 key(关闭则回退到服务器 env/yml 默认 key)。默认 true。 */
        private boolean yunwuManualKeyEnabled;
    }

    @Data
    public static class TextDTO {
        /** 脚本生成模型名称（自由输入，云雾中转）。 */
        private String defaultModel;
    }
}
