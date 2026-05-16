package com.reels.common.tenant;

import com.reels.common.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 读取 Controller 方法上的 {@link RequirePermission} / {@link RequireSuperAdmin},
 * 对照当前用户的角色权限表校验。拒绝时抛 BusinessException(403)。
 * <p>
 * 简单 cache:role → permissions set,避免每请求查库。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PermissionInterceptor implements HandlerInterceptor {

    private final RolePermissionMapper rolePermissionMapper;

    private final ConcurrentHashMap<String, List<String>> rolePermCache = new ConcurrentHashMap<>();

    @Override
    public boolean preHandle(HttpServletRequest request,
                             HttpServletResponse response,
                             Object handler) {
        if (!(handler instanceof HandlerMethod hm)) {
            return true;
        }

        Method method = hm.getMethod();
        Class<?> beanType = hm.getBeanType();

        // 1. 超管要求
        RequireSuperAdmin rsa = resolveAnnotation(method, beanType, RequireSuperAdmin.class);
        if (rsa != null) {
            if (!TenantContext.isSuperAdmin()) {
                log.warn("NO_PERMISSION [super-admin required] user={} path={}",
                        TenantContext.userId(), request.getRequestURI());
                throw ErrorCode.NO_PERMISSION.toException();
            }
            return true;
        }

        // 2. 普通权限要求
        RequirePermission rp = resolveAnnotation(method, beanType, RequirePermission.class);
        if (rp == null) {
            return true;
        }

        // 2.1 超管直接放行
        if (TenantContext.isSuperAdmin()) {
            return true;
        }

        // 2.2 未进入任何 workspace 不得访问受保护接口
        //    场景 A:已登录但未 switch-workspace。前端应跳 /workspace-select(D5)
        //    区别于场景 B(越权访问别人的工作区),场景 B 走 403002。
        String role = TenantContext.role();
        if (role == null) {
            log.warn("WORKSPACE_NOT_INITIALIZED user={} need={} path={}",
                    TenantContext.userId(), rp.value(), request.getRequestURI());
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }

        List<String> perms = rolePermCache.computeIfAbsent(
                role, rolePermissionMapper::listPermissionsByRole);

        if (!perms.contains(rp.value())) {
            log.warn("NO_PERMISSION user={} role={} need={} path={}",
                    TenantContext.userId(), role, rp.value(), request.getRequestURI());
            throw ErrorCode.NO_PERMISSION.toException();
        }

        return true;
    }

    private <A extends java.lang.annotation.Annotation> A resolveAnnotation(
            Method method, Class<?> beanType, Class<A> annotationType) {
        A a = method.getAnnotation(annotationType);
        if (a != null) return a;
        return beanType.getAnnotation(annotationType);
    }
}
