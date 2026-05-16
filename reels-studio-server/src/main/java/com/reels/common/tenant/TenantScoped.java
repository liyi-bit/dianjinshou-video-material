package com.reels.common.tenant;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记 Mapper 方法返回的数据受当前工作区租户隔离约束。
 * MyBatis 的 {@link com.reels.common.tenant.TenantSqlInterceptor}
 * 会在执行前用 JSqlParser 给 SELECT 语句自动追加
 * {@code WHERE {tablePrefix}.org_id = ? AND {tablePrefix}.workspace_id = ?}。
 * <p>
 * 示例:
 * <pre>
 * {@literal @}TenantScoped(table = "asset")
 * {@literal @}Select("SELECT * FROM asset WHERE status='active'")
 * List&lt;Asset&gt; listActive();
 * </pre>
 *
 * <p><b>当前用户为超级管理员时</b>,拦截器默认跳过 SQL 改写,允许看到全组织数据。
 * 若业务语义要求超管也受当前 workspace 隔离(如团队成员列表),设 {@link #force()} = true。
 *
 * <p><b>字段约定</b>:要求目标表至少含 {@code org_id} 字段;
 * 如只有 org_id 没有 workspace_id,把 {@link #workspaceScoped()} 设为 false。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface TenantScoped {
    /**
     * 被 scope 的表名 / 或者 SELECT FROM 子句中使用的别名。
     * 拦截器用这个名字来定位要注入的 WHERE 子句前缀。
     */
    String table();

    /**
     * 是否按 workspace_id 进一步隔离(默认 true)。
     * 某些表只有 org_id(例如 organization 自身)可设为 false。
     */
    boolean workspaceScoped() default true;

    /**
     * 强制租户过滤,即使当前用户是超级管理员也生效(默认 false)。
     * <p>
     * 适用于业务语义为「per-workspace 视图」的查询(如团队成员列表、
     * 通知列表),超管在切换到某个 workspace 后也只应看到该 workspace 的数据。
     */
    boolean force() default false;
}
