package com.reels.common.tenant;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记 Controller 方法或类需要的权限。
 * PermissionInterceptor 会在执行前校验当前用户是否拥有该权限。
 * <p>
 * 示例:{@code @RequirePermission("library:manage")}
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {
    /**
     * 权限字符串,如 "asset:delete"、"review:script" 等。
     * 取值范围见 V2 种子数据的 22 项权限字典。
     */
    String value();
}
