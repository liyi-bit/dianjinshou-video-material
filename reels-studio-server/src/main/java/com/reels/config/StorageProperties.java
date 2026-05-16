package com.reels.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "reels.storage")
public class StorageProperties {

    /**
     * 当前写入目标："minio"（默认）| "cos"。
     * 切换此字段即可在两个已配置的存储之间自由切换，无需删改另一方配置。
     */
    private String active = "minio";

    /** MinIO 配置（本地或远程部署均适用）。 */
    private MinioConfig minio;

    /** 腾讯云 COS 配置。 */
    private CosConfig cos;

    // ── 向后兼容 getter，供日志 / InfraSmokeRunner 使用 ─────────────────────

    /** 等同于 active 字段，供旧代码调用。 */
    public String getType() { return active; }

    /** 当前激活存储的 bucket 名称。 */
    public String getBucket() {
        if ("cos".equalsIgnoreCase(active)) {
            return cos != null ? cos.getBucket() : null;
        }
        return minio != null ? minio.getBucket() : null;
    }

    // ── 子配置类 ─────────────────────────────────────────────────────────────

    @Data
    public static class MinioConfig {
        private String endpoint;
        private String bucket;
        private String accessKey;
        private String secretKey;
        /** 自定义公网域名（可选，空则由 endpoint+bucket 推导）。 */
        private String publicBaseUrl;
    }

    @Data
    public static class CosConfig {
        private String bucket;
        private String region;
        private String accessKey;
        private String secretKey;
    }
}
