package com.reels.module.team.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * POST /api/v1/team/members/create · 管理员直接新建账号并加入当前工作区。
 * 不复用 AddTeamMemberRequest —— 那个是"加入已有用户"语义。
 */
@Data
public class CreateTeamMemberRequest {

    @NotBlank(message = "邮箱必填")
    @Email(message = "邮箱格式不合法")
    @Size(max = 190, message = "邮箱过长")
    private String email;

    @NotBlank(message = "显示名必填")
    @Size(min = 1, max = 50, message = "显示名长度 1-50")
    private String displayName;

    @NotBlank(message = "密码必填")
    @Size(min = 8, max = 128, message = "密码长度 8-128")
    private String password;

    @NotBlank(message = "角色必填")
    @Pattern(
        regexp = "ws_admin|reviewer|creator|editor|operator",
        message = "角色不合法：org_admin 角色需先添加后通过修改角色授予"
    )
    private String role;

    @Size(max = 500, message = "备注不超过 500 字")
    private String notes;
}
