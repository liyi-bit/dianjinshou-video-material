package com.reels.module.settings.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * PUT /api/v1/settings/workspace 请求体。全量覆盖语义,字段缺失 → 400001。
 * type 字段不可改(请求 DTO 不含),创建 workspace 时固定。
 *
 * <p>精简后只保留:基本信息(name/description) + 回收站自动清理。
 * 原区域语言 / AI 分析策略 / 功能开关三个分组已删除(无任何业务代码消费)。</p>
 */
@Data
public class UpdateWorkspaceSettingsRequest {

    @NotBlank
    @Size(max = 100)
    private String name;

    @Size(max = 500)
    private String description;

    @NotNull
    @Valid
    private AutoCleanup autoCleanup;

    @Data
    public static class AutoCleanup {
        @NotNull
        private Boolean enabled;

        @NotNull
        private Integer retentionDays;
    }
}
