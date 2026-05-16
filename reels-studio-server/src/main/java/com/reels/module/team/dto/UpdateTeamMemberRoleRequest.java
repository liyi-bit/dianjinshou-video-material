package com.reels.module.team.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * PUT /api/v1/team/members/{userId}/role 请求体。
 * role 接受 6 全集(含 org_admin),但 service 层会再查当前用户角色判断是否允许授予(400012)。
 */
@Data
public class UpdateTeamMemberRoleRequest {

    @NotBlank
    @Pattern(regexp = "org_admin|ws_admin|reviewer|creator|editor|operator",
             message = "角色不合法")
    private String role;
}
