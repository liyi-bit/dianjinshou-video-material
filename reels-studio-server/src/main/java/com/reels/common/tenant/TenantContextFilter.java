package com.reels.common.tenant;

import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import com.reels.module.auth.entity.UserAccount;
import com.reels.module.auth.mapper.UserAccountMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 从 Sa-Token 的 token-session 读 userId/orgId/workspaceId/role 写入 {@link TenantContext},
 * 供后续 {@link PermissionInterceptor} 与 {@link TenantSqlInterceptor} 使用。
 *
 * <p>必须作为 HandlerInterceptor 注册(非 Servlet Filter),
 * 否则 {@code StpUtil.isLogin()} 拿不到 Spring 的 RequestContextHolder。
 *
 * <p>注册顺序:在 Sa-Token SaInterceptor(login 校验)之后,在
 * {@link PermissionInterceptor} 之前。见 {@link com.reels.config.SaTokenConfig}。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TenantContextFilter implements HandlerInterceptor {

    private final UserAccountMapper userMapper;

    @Override
    public boolean preHandle(HttpServletRequest request,
                             HttpServletResponse response,
                             Object handler) {
        if (!StpUtil.isLogin()) {
            return true;
        }
        Long userId;
        try {
            userId = Long.valueOf(StpUtil.getLoginIdAsString());
        } catch (NumberFormatException e) {
            log.warn("tenant interceptor: loginId not numeric");
            return true;
        }

        SaSession session = StpUtil.getTokenSession();
        Long orgId = readLong(session, "orgId");
        Long workspaceId = readLong(session, "workspaceId");
        String role = (String) session.get("role");

        Boolean superAdmin = (Boolean) session.get("isSuperAdmin");
        if (superAdmin == null) {
            UserAccount u = userMapper.findById(userId);
            superAdmin = u != null && Boolean.TRUE.equals(u.getIsSuperAdmin());
            session.set("isSuperAdmin", superAdmin);
        }

        TenantContext.set(TenantContext.Ctx.builder()
                .userId(userId)
                .orgId(orgId)
                .workspaceId(workspaceId)
                .role(role)
                .superAdmin(superAdmin)
                .build());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request,
                                HttpServletResponse response,
                                Object handler,
                                Exception ex) {
        TenantContext.clear();
    }

    private Long readLong(SaSession session, String key) {
        Object v = session.get(key);
        if (v == null) return null;
        if (v instanceof Number n) return n.longValue();
        try {
            return Long.valueOf(v.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
