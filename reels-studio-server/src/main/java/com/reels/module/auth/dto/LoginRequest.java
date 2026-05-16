package com.reels.module.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginRequest {
    @NotBlank
    @Email
    private String email;

    @NotBlank
    private String password;

    /**
     * 勾选「记住我」:当次 token 有效期延长到 30 天(默认 7 天)。
     */
    private Boolean rememberMe;

    /**
     * 可选:登录成功后前端回跳的目标地址(计划书 v3.5 修订 10 / D5)。
     * 后端仅透传,不做任何校验或重定向。
     */
    private String redirectUri;
}
