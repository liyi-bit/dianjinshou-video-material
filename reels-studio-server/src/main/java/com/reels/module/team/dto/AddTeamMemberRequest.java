package com.reels.module.team.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.Data;

/**
 * POST /api/v1/team/members 请求体。
 * role @Pattern **排除 org_admin**:org_admin 身份只能通过 PUT role 由另一个 org_admin 授予
 * (brainstorming Q5 a 决策的第一道 Bean Validation 守,配合 400012 兜底)。
 */
@Data
public class AddTeamMemberRequest {

    @NotNull
    @Positive
    private Long userId;

    @NotBlank
    @Pattern(regexp = "ws_admin|reviewer|creator|editor|operator",
             message = "不允许直接添加 org_admin 角色,请先加入后再通过 PUT /role 由组织管理员授予")
    private String role;
}
