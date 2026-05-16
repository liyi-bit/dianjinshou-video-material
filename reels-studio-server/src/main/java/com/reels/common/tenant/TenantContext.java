package com.reels.common.tenant;

import lombok.Builder;
import lombok.Data;

/**
 * 请求级租户上下文。由 {@link TenantContextFilter} 在请求入口填充,
 * Service/Mapper 层通过 {@link #current()} 读取。
 * <p>
 * 字段含义:
 * <ul>
 *   <li>{@code userId} — user_account.id</li>
 *   <li>{@code orgId} — organization.id;未选工作区前为 null</li>
 *   <li>{@code workspaceId} — workspace.id;未选工作区前为 null</li>
 *   <li>{@code role} — 在该工作区内的角色;未选工作区前为 null</li>
 *   <li>{@code superAdmin} — 系统超管,绕过 workspace 隔离</li>
 * </ul>
 */
public final class TenantContext {

    private static final ThreadLocal<Ctx> HOLDER = new ThreadLocal<>();

    private TenantContext() {}

    public static void set(Ctx ctx) {
        HOLDER.set(ctx);
    }

    public static Ctx current() {
        return HOLDER.get();
    }

    public static boolean hasContext() {
        return HOLDER.get() != null;
    }

    public static Long userId() {
        Ctx c = HOLDER.get();
        return c == null ? null : c.userId;
    }

    public static Long orgId() {
        Ctx c = HOLDER.get();
        return c == null ? null : c.orgId;
    }

    public static Long workspaceId() {
        Ctx c = HOLDER.get();
        return c == null ? null : c.workspaceId;
    }

    public static String role() {
        Ctx c = HOLDER.get();
        return c == null ? null : c.role;
    }

    public static boolean isSuperAdmin() {
        Ctx c = HOLDER.get();
        return c != null && Boolean.TRUE.equals(c.superAdmin);
    }

    public static void clear() {
        HOLDER.remove();
    }

    @Data
    @Builder
    public static class Ctx {
        private Long userId;
        private Long orgId;
        private Long workspaceId;
        private String role;
        private Boolean superAdmin;
    }
}
