package com.reels.module.team.dto;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * GET /api/v1/team/members · PageResult 元素。
 * id = user_workspace_role.id;userId = user_account.id(FK bigint,PUT/DELETE 路径参数)。
 */
@Data
public class TeamMemberDTO {
    private Long id;
    private Long userId;
    private String userCode;            // "USR-XXXXX"
    private String displayName;
    private String email;
    private String avatarUrl;
    private String role;                // schema 6 枚举
    private String roleLabel;           // 中文 label
    private OffsetDateTime joinedAt;
    private OffsetDateTime lastAccessedAt;
    private Boolean isSelf;             // 是否是当前登录用户
    private String notes;               // V27 加 · 工作区级备注（仅 member:manage 可见/可改）
}
