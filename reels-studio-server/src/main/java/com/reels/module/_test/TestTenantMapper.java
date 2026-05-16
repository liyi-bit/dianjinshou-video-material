package com.reels.module._test;

import com.reels.common.tenant.TenantScoped;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * TASK-M1-003 演示用 Mapper:证明 {@link com.reels.common.tenant.TenantSqlInterceptor}
 * 会给 {@code @TenantScoped} 标记的 SELECT 自动追加 WHERE org_id=?。
 *
 * <p>超管:跳过改写,返回所有 workspace。
 * <p>非超管 + 已 switch-workspace:返回当前 org 的 workspace。
 */
@Mapper
public interface TestTenantMapper {

    /**
     * workspace 表只有 org_id 没有 workspace_id 字段(它 id 本身就是 workspace 的主键),
     * 所以 workspaceScoped=false。
     */
    @TenantScoped(table = "workspace", workspaceScoped = false)
    @Select("SELECT id, name, org_id FROM workspace ORDER BY id")
    List<Map<String, Object>> listAllWorkspaces();
}
