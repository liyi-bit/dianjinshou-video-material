package com.reels.module.settings.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * storage_policy 表的行映射。config 列走 ::text cast 读为 String,service 层反序列化。
 * workspace_id 可空:NULL = 组织级默认,非 NULL = workspace 级覆盖。
 */
@Data
public class StoragePolicyRow {
    private Long id;
    private Long orgId;
    private Long workspaceId;       // null = 组织级
    private String name;
    private String type;            // M1 只允许 "minio"
    private String configJson;      // config::text
    private Boolean isDefault;
    private Long createdBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
