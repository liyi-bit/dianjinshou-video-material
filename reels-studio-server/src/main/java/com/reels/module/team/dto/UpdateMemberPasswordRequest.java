package com.reels.module.team.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateMemberPasswordRequest {

    @NotBlank(message = "新密码必填")
    @Size(min = 8, max = 128, message = "密码长度 8-128")
    private String newPassword;
}
