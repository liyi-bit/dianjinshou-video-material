package com.reels.module.settings.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * PUT /api/v1/settings/ai-model 请求体（仅超管可调用）。
 *
 * <p>视觉：defaultModel 为自由模型名称（通过云雾中转），yunwuApiKey 为空时不更新 DB。
 * 语音：secretId / secretKey 含脱敏占位符时后端识别为"未改动"，保留 DB 原值。</p>
 */
@Data
public class UpdateAiModelSettingsRequest {
    @NotNull
    @Valid
    private SpeechPayload speech;

    @NotNull
    @Valid
    private VisionPayload vision;

    @Valid
    private TextPayload text;

    @Data
    public static class SpeechPayload {
        private String secretId;
        private String secretKey;
    }

    @Data
    public static class VisionPayload {
        @NotBlank(message = "视觉模型名不能为空")
        private String defaultModel;
        /** 云雾 API Key，空字符串 = 不更新。 */
        private String yunwuApiKey;
        /** 启用管理后台手动 key。null = 不更新;false 时生效 key 回退到 env/yml。 */
        private Boolean yunwuManualKeyEnabled;
    }

    @Data
    public static class TextPayload {
        /** 脚本生成模型名称，空字符串 = 不更新（保留原值）。 */
        private String defaultModel;
    }
}
