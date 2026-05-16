package com.reels.module.settings.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

/**
 * workspace.settings JSONB 列的 POJO,供 Jackson 反序列化。
 * 字段名严格对齐 V11 种子数据(camelCase),Jackson 默认配置直读。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class WorkspaceSettingsJson {
    private AutoCleanup autoCleanup;
    private AiModel aiModel;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AutoCleanup {
        private Boolean enabled;
        private Integer retentionDays;
    }

    /**
     * AI 模型配置子节点(新增 · TASK-SETTINGS-AI-MODEL)。
     *
     * <p>语音固定走腾讯云 ASR(单一引擎,无 engine 切换);视觉从
     * {@code application.yml reels.ai.yunwu.presets} 的 5 个 preset 中挑一个作
     * workspace 级默认。secretKey **明文** 存 JSONB,MVP 方案,收口加密 TODO。</p>
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AiModel {
        private Speech speech;
        /** 视觉默认引擎 code(对应 yunwu preset code)。 */
        private String visionDefaultEngine;

        @Data
        @JsonIgnoreProperties(ignoreUnknown = true)
        public static class Speech {
            /** 固定 "tencent-cloud-asr",未来切换引擎时保留 code 字段。 */
            private String engine;
            private String secretId;
            // TODO(enc): secretKey 目前明文,后续走 Jasypt 对称加密字段。
            private String secretKey;
        }
    }
}
