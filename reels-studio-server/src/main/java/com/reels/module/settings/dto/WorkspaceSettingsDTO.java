package com.reels.module.settings.dto;

import com.reels.module.settings.entity.WorkspaceSettingsJson;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * GET /api/v1/settings/workspace 响应体。
 *
 * <p>精简后字段 = workspace 表顶部字段(workspaceId / name / description / type / updatedAt)
 * + settings jsonb 里的 autoCleanup。区域语言 / AI 分析策略 / 功能开关三个分组已删除。</p>
 */
@Data
public class WorkspaceSettingsDTO {
    private String workspaceId;     // 业务 code "WS-XXXXX",不是 DB bigint id
    private String name;
    private String description;
    private String type;            // "personal" | "team"
    private WorkspaceSettingsJson.AutoCleanup autoCleanup;
    private OffsetDateTime updatedAt;
}
