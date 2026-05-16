package com.reels.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import com.reels.common.tenant.PermissionInterceptor;
import com.reels.common.tenant.TenantContextFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class SaTokenConfig implements WebMvcConfigurer {

    private final TenantContextFilter tenantContextFilter;
    private final PermissionInterceptor permissionInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 1. 登录校验(Sa-Token)
        registry.addInterceptor(new SaInterceptor(handle -> StpUtil.checkLogin()))
                .addPathPatterns("/api/v1/**")
                .excludePathPatterns(
                        "/api/health",
                        "/api/v1/auth/login",
                        "/api/v1/public/**"  // V43 · 脚本预览帧公开代理,匿名可访问
                )
                .order(0);

        // 2. 填充 TenantContext(从 Sa-Token token-session)
        registry.addInterceptor(tenantContextFilter)
                .addPathPatterns("/api/v1/**")
                .excludePathPatterns(
                        "/api/health",
                        "/api/v1/auth/login",
                        "/api/v1/public/**"
                )
                .order(1);

        // 3. 权限校验(@RequirePermission / @RequireSuperAdmin)
        //    必须在 tenantContextFilter 之后,依赖上下文已填充
        registry.addInterceptor(permissionInterceptor)
                .addPathPatterns("/api/v1/**")
                .excludePathPatterns(
                        "/api/health",
                        "/api/v1/auth/login",
                        "/api/v1/public/**"
                )
                .order(2);
    }
}
