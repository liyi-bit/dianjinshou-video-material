package com.reels.module.settings.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.module.settings.entity.WorkspaceSettingsRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * M1-016 workspace 设置子页 mapper。
 *
 * SELECT 走 @TenantScoped(table="workspace") 自动追加 org_id + workspace_id 过滤;
 * UPDATE 不被 TenantSqlInterceptor 拦截,WHERE 子句手写租户条件 + id == workspaceId 自举。
 */
@Mapper
public interface WorkspaceSettingsMapper {

    @Select("SELECT id, workspace_id AS workspace_code, name, description, type, " +
            "       settings::text AS settings_json, updated_at " +
            "  FROM workspace " +
            " WHERE id = #{id}")
    WorkspaceSettingsRow findByIdForSettings(@Param("id") Long id);

    @Update("UPDATE workspace " +
            "   SET name = #{name}, " +
            "       description = #{description}, " +
            "       settings = #{settingsJson}::jsonb, " +
            "       updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND id = #{workspaceId}")
    int updateSettings(@Param("id") Long id,
                       @Param("orgId") Long orgId,
                       @Param("workspaceId") Long workspaceId,
                       @Param("name") String name,
                       @Param("description") String description,
                       @Param("settingsJson") String settingsJson);
}
