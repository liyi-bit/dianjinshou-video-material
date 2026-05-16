package com.reels.module.settings.dto;

import lombok.Data;

/**
 * GET 响应内嵌对象。config 字段脱敏版:
 *   - accessKey:前 4 位 + "****",如 "minioadmin" → "mini****"
 *   - secretKey:固定 "***"(长度不泄漏)
 */
@Data
public class StorageConfigResponseDTO {
    private String endpoint;
    private String bucket;
    private String region;
    private String accessKey;       // 脱敏
    private String secretKey;       // 脱敏
}
