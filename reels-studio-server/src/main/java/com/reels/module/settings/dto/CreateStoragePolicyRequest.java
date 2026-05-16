package com.reels.module.settings.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * POST /api/v1/settings/storage-policies 请求体。
 *
 * type 走 @Pattern(regexp="minio") 硬限制(M1-016 Q3 撤回 400007,由 Bean Validation 兜底 400001)。
 * workspaceId 可空:null = 组织级,非 null 必须 = 当前 WS(service 层校验,否则 403002)。
 */
@Data
public class CreateStoragePolicyRequest {

    @NotBlank
    @Size(max = 100)
    private String name;

    @NotBlank
    @Pattern(regexp = "minio|cos", message = "当前支持 minio / cos 两种存储类型")
    private String type;

    @NotNull
    @Valid
    private StorageConfigDTO config;

    /** null = 组织级默认;非 null 必须 = 当前 WS(service 层校验) */
    private Long workspaceId;

    /** 默认 false。设 true 时 service 层会自动翻转同 scope 其他行(Q5b a) */
    private Boolean isDefault = false;
}
