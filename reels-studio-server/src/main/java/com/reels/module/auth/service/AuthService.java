package com.reels.module.auth.service;

import cn.dev33.satoken.stp.SaLoginModel;
import cn.dev33.satoken.stp.StpUtil;
import com.reels.common.ErrorCode;
import com.reels.module.auth.dto.ChangePasswordRequest;
import com.reels.module.auth.dto.LoginRequest;
import com.reels.module.auth.dto.LoginResponse;
import com.reels.module.auth.dto.SwitchWorkspaceResponse;
import com.reels.module.auth.dto.UserDTO;
import com.reels.module.auth.dto.WorkspaceDTO;
import com.reels.module.auth.entity.UserAccount;
import com.reels.module.auth.entity.UserWorkspaceView;
import com.reels.module.auth.mapper.UserAccountMapper;
import com.reels.module.auth.mapper.UserWorkspaceMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    /** 默认 token 有效期(7 天),与 application.yml sa-token.timeout 保持一致 */
    private static final long DEFAULT_TIMEOUT_SECONDS = 7L * 24 * 3600;
    /** 勾选「记住我」时的 token 有效期(30 天) */
    private static final long REMEMBER_ME_TIMEOUT_SECONDS = 30L * 24 * 3600;

    private final UserAccountMapper userMapper;
    private final UserWorkspaceMapper workspaceMapper;

    public LoginResponse login(LoginRequest req) {
        UserAccount user = userMapper.findByEmail(req.getEmail());
        if (user == null || !"active".equals(user.getStatus())
                || !BCrypt.checkpw(req.getPassword(), user.getPasswordHash())) {
            // 邮箱不存在、状态非 active、密码错,一律返回 BAD_CREDENTIALS,不泄漏账号存在性
            throw ErrorCode.BAD_CREDENTIALS.toException();
        }

        // 动态 token 有效期:rememberMe=true → 30 天,否则 7 天
        long timeout = Boolean.TRUE.equals(req.getRememberMe())
                ? REMEMBER_ME_TIMEOUT_SECONDS
                : DEFAULT_TIMEOUT_SECONDS;

        // 登录:未选工作区 session,只带 userId。前端调用 switch-workspace 后才拿到
        // 带 orgId/workspaceId 的新 token。
        // 并发登录 & 不共享 token 在 application.yml 中全局配置
        // (sa-token.is-concurrent=true, sa-token.is-share=false)。
        StpUtil.login(user.getId(), new SaLoginModel().setTimeout(timeout));
        String token = StpUtil.getTokenValue();
        StpUtil.getTokenSession().set("userId", user.getId());

        userMapper.touchLastLogin(user.getId());
        List<UserWorkspaceView> views = workspaceMapper.listWorkspacesOfUser(user.getId());

        LoginResponse resp = new LoginResponse();
        resp.setToken(token);
        resp.setExpiresIn(currentTokenExpiresIn());
        resp.setRefreshToken(null);   // M1-Sprint5+ 真 refresh token
        resp.setUser(UserDTO.from(user));
        resp.setWorkspaces(views.stream().map(WorkspaceDTO::from).toList());
        resp.setRedirectUri(req.getRedirectUri());
        return resp;
    }

    /**
     * Sa-Token 把 timeout 用秒数返回(-1 = 永久,-2 = 不存在/过期)。
     * v3.5 spec 的 expiresIn 是「剩余可用秒数」,这里直接返回 Sa-Token 的当前 timeout。
     * 默认 7 天,勾选「记住我」登录为 30 天。
     * -1 / -2 都正常化为 0,前端按 0 立即触发 logout 即可。
     */
    private long currentTokenExpiresIn() {
        long t = StpUtil.getTokenTimeout();
        return t < 0 ? 0L : t;
    }

    /**
     * 已登录用户自助修改密码。校验当前密码正确后替换 hash。
     * 改密成功后不强制踢出 token,维持当前会话。
     */
    public void changePassword(ChangePasswordRequest req) {
        Long userId = Long.valueOf(StpUtil.getLoginId().toString());
        UserAccount user = userMapper.findById(userId);
        if (user == null) {
            throw ErrorCode.USER_NOT_FOUND.toException();
        }
        if (!BCrypt.checkpw(req.getCurrentPassword(), user.getPasswordHash())) {
            throw ErrorCode.BAD_CREDENTIALS.toException();
        }
        if (req.getCurrentPassword().equals(req.getNewPassword())) {
            throw ErrorCode.PASSWORD_SAME_AS_CURRENT.toException();
        }
        String hash = BCrypt.hashpw(req.getNewPassword(), BCrypt.gensalt(12));
        userMapper.updatePasswordHash(userId, hash);
        log.info("[auth] self password changed userId={}", userId);
    }

    public void logout() {
        StpUtil.logout();
    }

    /**
     * 续期当前 token 的 timeout,返回当前 token。
     */
    public String refresh() {
        StpUtil.checkLogin();
        StpUtil.renewTimeout(StpUtil.getTokenTimeout() > 0
                ? StpUtil.getTokenTimeout() + 3600
                : 86400L);
        return StpUtil.getTokenValue();
    }

    public List<WorkspaceDTO> listMyWorkspaces() {
        Long userId = getCurrentUserId();
        return workspaceMapper.listWorkspacesOfUser(userId).stream()
                .map(WorkspaceDTO::from)
                .toList();
    }

    public SwitchWorkspaceResponse switchWorkspace(Long workspaceId) {
        Long userId = getCurrentUserId();
        UserWorkspaceView ms = workspaceMapper.findMembership(userId, workspaceId);
        boolean isMember = (ms != null);

        if (!isMember) {
            // 超级管理员可切换到任意工作区,无需 membership 记录
            UserAccount user = userMapper.findById(userId);
            if (user == null || !Boolean.TRUE.equals(user.getIsSuperAdmin())) {
                throw ErrorCode.WORKSPACE_NOT_ACCESSIBLE.toException();
            }
            ms = workspaceMapper.findWorkspaceByIdIgnoreMembership(workspaceId);
            if (ms == null) {
                throw ErrorCode.WORKSPACE_NOT_ACCESSIBLE.toException();
            }
        }

        // 签发一个新 token,携带 orgId/workspaceId/role 的 session 数据。
        // 旧 token 仍然有效且携带旧的上下文(满足验收项 4)。
        StpUtil.login(userId);
        String newToken = StpUtil.getTokenValue();
        StpUtil.getTokenSession().set("userId", userId);
        StpUtil.getTokenSession().set("orgId", ms.getOrgId());
        StpUtil.getTokenSession().set("workspaceId", ms.getWorkspaceId());
        StpUtil.getTokenSession().set("role", ms.getRole());

        if (isMember) {
            // M1-015 / UX-05:打卡 last_accessed_at 用于「最近访问」排序(仅 member 有 uwr 行)
            workspaceMapper.touchLastAccessed(userId, workspaceId);
            // 重新查一次拿到打卡后的 lastAccessedAt + 最新 assetCount(可能在切换之间被改)
            UserWorkspaceView fresh = workspaceMapper.findMembership(userId, workspaceId);
            ms = fresh != null ? fresh : ms;
        }

        SwitchWorkspaceResponse resp = new SwitchWorkspaceResponse();
        resp.setToken(newToken);
        resp.setWorkspace(WorkspaceDTO.from(ms));
        return resp;
    }

    private Long getCurrentUserId() {
        Object raw = StpUtil.getLoginId();
        return Long.valueOf(raw.toString());
    }
}
