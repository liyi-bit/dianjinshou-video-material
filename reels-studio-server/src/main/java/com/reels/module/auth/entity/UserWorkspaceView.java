package com.reels.module.auth.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * 联表查询结果:当前用户可访问的工作区(workspace + organization + role + 聚合统计)。
 * M1-015 起新增 type / lastAccessedAt / memberCount / assetCount。
 */
@Data
public class UserWorkspaceView {
    private Long workspaceId;         // workspace.id
    private String workspaceCode;     // workspace.workspace_id (WS-XXXXX)
    private String workspaceName;
    private String workspaceDescription;
    private String workspaceType;     // workspace.type ('personal' | 'team'),V9 起
    private Long orgId;               // organization.id
    private String orgCode;           // organization.org_id (ORG-XXXXX)
    private String orgName;
    private String role;              // user_workspace_role.role
    private OffsetDateTime lastAccessedAt;  // user_workspace_role.last_accessed_at,V9 起
    private Long memberCount;         // 子查询 COUNT(DISTINCT user_id) FROM uwr WHERE workspace_id=w.id
    private Long assetCount;          // 子查询 COUNT(*) FROM asset WHERE workspace_id=w.id AND is_deleted=FALSE
}
