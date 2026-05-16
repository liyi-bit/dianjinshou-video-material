package com.reels.module.auth.dto;

import lombok.Data;

import java.util.List;

@Data
public class LoginResponse {
    private String token;
    /**
     * Sa-Token 当前的剩余 timeout(秒)。M1-015 起新增。
     * 前端按 expiresIn - 60 提前调 /auth/refresh 续期,避免刚好 401。
     */
    private Long expiresIn;
    /**
     * 真正的 OAuth2 refresh token,需独立表 + 旋转语义,M1-Sprint5+ 实现。
     * 当前阶段固定 null,前端不要依赖 —— 续期统一走 /auth/refresh + 同 token。
     */
    private String refreshToken;
    private UserDTO user;
    private List<WorkspaceDTO> workspaces;
    /**
     * 透传 request 中的 redirectUri,前端据此决定登录后是否回跳(D5)。
     */
    private String redirectUri;
}
