package com.reels.module.team.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * user_workspace_role JOIN user_account 的薄只读行。
 * mapper 直接 SELECT 成这个形状,service 层再组装 TeamMemberDTO(+ isSelf/roleLabel 计算)。
 */
@Data
public class TeamMemberRow {
    // user_workspace_role 侧
    private Long id;
    private Long userId;            // FK → user_account.id
    private Long workspaceId;
    private Long orgId;
    private String role;            // V1 CHECK 6 枚举
    private OffsetDateTime joinedAt;
    private OffsetDateTime lastAccessedAt;  // V9 加
    private Long invitedBy;
    private String notes;           // V27 加 · 工作区级备注

    // user_account JOIN 侧
    private String userCode;        // ua.user_id "USR-XXXXX"(与 uwr.user_id 区分)
    private String displayName;
    private String email;
    private String avatarUrl;
    private String status;
}
