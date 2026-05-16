package com.reels.module.auth.entity;

import lombok.Data;

/**
 * workspace 表的简单映射，供 WorkspaceMapper INSERT 使用。
 */
@Data
public class WorkspaceRow {
    private Long id;
    private String workspaceCode;   // workspace_id 列，WS-XXXXXXXX
    private Long orgId;
    private String name;
    private String description;
    private String type;            // 'personal' | 'team'
    private Long createdBy;
}
