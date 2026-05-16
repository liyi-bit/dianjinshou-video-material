package com.reels.module.auth.controller;

import com.reels.common.Result;
import com.reels.module.auth.dto.ChangePasswordRequest;
import com.reels.module.auth.dto.LoginRequest;
import com.reels.module.auth.dto.LoginResponse;
import com.reels.module.auth.dto.SwitchWorkspaceRequest;
import com.reels.module.auth.dto.SwitchWorkspaceResponse;
import com.reels.module.auth.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest req) {
        return Result.ok(authService.login(req));
    }

    @PostMapping("/logout")
    public Result<Void> logout() {
        authService.logout();
        return Result.ok();
    }

    @PostMapping("/refresh")
    public Result<Map<String, String>> refresh() {
        String token = authService.refresh();
        return Result.ok(Map.of("token", token));
    }

    @PostMapping("/switch-workspace")
    public Result<SwitchWorkspaceResponse> switchWorkspace(
            @Valid @RequestBody SwitchWorkspaceRequest req) {
        return Result.ok(authService.switchWorkspace(req.getWorkspaceId()));
    }

    /**
     * 已登录用户自助修改密码(需验证当前密码)。
     * 忘记密码场景走管理员重置,不提供邮件验证码流程。
     */
    @PostMapping("/profile/password")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordRequest req) {
        authService.changePassword(req);
        return Result.ok();
    }
}
