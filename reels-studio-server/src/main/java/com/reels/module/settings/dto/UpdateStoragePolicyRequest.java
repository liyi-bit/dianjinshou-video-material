package com.reels.module.settings.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * PUT /api/v1/settings/storage-policies/{id} 请求体。
 *
 * 所有字段 optional,只更新传入的字段(部分更新语义)。
 * 不含 workspaceId(scope 创建后不可改)。
 * 不含 type(M1 只有 minio,改 type 无意义且危险)。
 */
@Data
public class UpdateStoragePolicyRequest {

    @Size(max = 100)
    private String name;

    @Valid
    private StorageConfigDTO config;

    /** 设 true 时自动翻转同 scope 其他行;设 false 允许(可取消唯一 default) */
    private Boolean isDefault;
}
