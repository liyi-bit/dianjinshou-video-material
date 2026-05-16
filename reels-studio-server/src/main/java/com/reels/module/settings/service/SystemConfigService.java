package com.reels.module.settings.service;

import com.reels.module.settings.mapper.GlobalConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * 系统级全局配置服务（超管专属）。
 * 读写 global_config 表，key-value 结构。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SystemConfigService {

    public static final String KEY_YUNWU_API_KEY = "yunwu.api-key";
    /** 开关:是否启用管理后台手动配置的云雾 API Key;关闭时强制回退到服务器 .env / application.yml */
    public static final String KEY_YUNWU_MANUAL_ENABLED = "yunwu.api-key.manual-enabled";
    public static final String KEY_TEXT_MODEL = "text.default-model";
    public static final String DEFAULT_TEXT_MODEL = "qwen-turbo";

    private final GlobalConfigMapper mapper;

    public Optional<String> get(String key) {
        String v = mapper.findByKey(key);
        return (v == null || v.isBlank()) ? Optional.empty() : Optional.of(v);
    }

    public void set(String key, String value) {
        mapper.upsert(key, value);
        log.info("[system-config] set key={}", key);
    }

    /** 原始 DB 值,不考虑开关状态。用于配置页回显"是否已配置"。 */
    public Optional<String> getYunwuApiKey() {
        return get(KEY_YUNWU_API_KEY);
    }

    public void setYunwuApiKey(String apiKey) {
        set(KEY_YUNWU_API_KEY, apiKey);
    }

    /**
     * 考虑开关的"生效 key":开关 OFF 时返回 empty(让调用方回退到 env/yml)。
     * VisionEngineRegistry.resolveApiKey() / AI 测试端点 一律走此方法。
     */
    public Optional<String> getEffectiveYunwuApiKey() {
        if (!isYunwuManualEnabled()) return Optional.empty();
        return getYunwuApiKey();
    }

    /** 开关默认值为 true(向后兼容:以前没有开关,保持旧行为"DB key 优先")。 */
    public boolean isYunwuManualEnabled() {
        return get(KEY_YUNWU_MANUAL_ENABLED).map(v -> !"false".equalsIgnoreCase(v.trim())).orElse(true);
    }

    public void setYunwuManualEnabled(boolean enabled) {
        set(KEY_YUNWU_MANUAL_ENABLED, enabled ? "true" : "false");
    }

    public String getTextDefaultModel() {
        return get(KEY_TEXT_MODEL).orElse(DEFAULT_TEXT_MODEL);
    }

    public void setTextDefaultModel(String model) {
        set(KEY_TEXT_MODEL, model);
    }
}
