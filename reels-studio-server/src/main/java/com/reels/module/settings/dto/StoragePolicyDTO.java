package com.reels.module.settings.dto;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * GET /api/v1/settings/storage-policies 响应项。
 * scope 字段是计算字段:workspaceId == null → "org",否则 "workspace"。便于 fe badge 区分。
 */
@Data
public class StoragePolicyDTO {
    private Long id;
    private Long workspaceId;               // null = 组织级默认
    private String scope;                   // "org" | "workspace" · 计算字段
    private String name;
    private String type;                    // M1 固定 "minio"
    private StorageConfigResponseDTO config;
    private Boolean isDefault;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
