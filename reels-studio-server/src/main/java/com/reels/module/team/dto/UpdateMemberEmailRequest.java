package com.reels.module.team.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 管理员修改成员邮箱(镜像 UpdateMemberPasswordRequest)。
 */
@Data
public class UpdateMemberEmailRequest {

    @NotBlank(message = "邮箱必填")
    @Email(message = "邮箱格式不合法")
    private String email;
}
