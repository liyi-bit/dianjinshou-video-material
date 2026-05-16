package com.reels.module.settings.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * workspace 表的薄只读行,仅供 settings 端点使用。不复用 Workspace entity 避免耦合。
 * settings 列作为 String 读出(走 ::text cast),service 层再 ObjectMapper.readValue。
 */
@Data
public class WorkspaceSettingsRow {
    private Long id;
    private String workspaceCode;   // workspace.workspace_id 业务码 "WS-XXXXX"
    private String name;
    private String description;
    private String type;            // "personal" | "team"
    private String settingsJson;    // settings::text
    private OffsetDateTime updatedAt;
}
