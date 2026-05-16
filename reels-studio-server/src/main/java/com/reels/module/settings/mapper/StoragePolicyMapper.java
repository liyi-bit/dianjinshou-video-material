package com.reels.module.settings.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.module.settings.entity.StoragePolicyRow;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * M1-016 存储策略 mapper。
 *
 * 所有 SELECT 走 @TenantScoped(workspaceScoped=false),只自动追加 org_id,
 * workspace_id 由 SQL 手动处理(两层全返:org 级 NULL + 当前 WS 级)。
 *
 * UPDATE / DELETE / INSERT 不被 TenantSqlInterceptor 拦截,必须手写 org_id 兜底。
 * service 层额外做 scope 校验(跨 WS 归并到 404006)。
 */
@Mapper
public interface StoragePolicyMapper {

    /** Q5a · 两层全返:workspace_id IS NULL(org 级) + workspace_id = 当前 WS */
    @TenantScoped(table = "storage_policy", workspaceScoped = false)
    @Select("SELECT id, org_id, workspace_id, name, type, config::text AS config_json, " +
            "       is_default, created_by, created_at, updated_at " +
            "  FROM storage_policy " +
            " WHERE deleted_at IS NULL " +
            "   AND (workspace_id IS NULL OR workspace_id = #{currentWs,jdbcType=BIGINT}) " +
            " ORDER BY is_default DESC, created_at ASC")
    List<StoragePolicyRow> listOrgAndWorkspace(@Param("currentWs") Long currentWs);

    /** findById · 不强制 workspace 过滤,service 层用 validateScope 做 F5 守 */
    @TenantScoped(table = "storage_policy", workspaceScoped = false)
    @Select("SELECT id, org_id, workspace_id, name, type, config::text AS config_json, " +
            "       is_default, created_by, created_at, updated_at " +
            "  FROM storage_policy " +
            " WHERE id = #{id} AND deleted_at IS NULL")
    StoragePolicyRow findById(@Param("id") Long id);

    @Insert("INSERT INTO storage_policy (org_id, workspace_id, name, type, config, is_default, created_by) " +
            "VALUES (#{orgId}, #{workspaceId,jdbcType=BIGINT}, #{name}, #{type}, " +
            "        #{configJson}::jsonb, #{isDefault}, #{createdBy})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(StoragePolicyRow row);

    @Update("UPDATE storage_policy " +
            "   SET name = #{name}, " +
            "       config = #{configJson}::jsonb, " +
            "       is_default = #{isDefault}, " +
            "       updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND deleted_at IS NULL")
    int update(StoragePolicyRow row);

    @Update("UPDATE storage_policy " +
            "   SET deleted_at = NOW(), updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND deleted_at IS NULL")
    int softDelete(@Param("id") Long id, @Param("orgId") Long orgId);

    /**
     * 查找指定 org/workspace 的默认存储策略。
     * 不使用 @TenantScoped,适合后台任务(StorageClientFactory)调用。
     * workspace 级策略优先于 org 级策略(ORDER BY workspace_id NULLS LAST)。
     */
    @Select("SELECT id, org_id, workspace_id, name, type, config::text AS config_json, " +
            "       is_default, created_by, created_at, updated_at " +
            "  FROM storage_policy " +
            " WHERE org_id = #{orgId} " +
            "   AND is_default = true " +
            "   AND deleted_at IS NULL " +
            "   AND (workspace_id = #{wsId} OR workspace_id IS NULL) " +
            " ORDER BY workspace_id NULLS LAST " +
            " LIMIT 1")
    StoragePolicyRow findDefaultForWorkspace(@Param("orgId") Long orgId, @Param("wsId") Long wsId);

    /** Q5b · 同 scope 翻转其他行。scope = (org_id, workspace_id) 或 (org_id, NULL) */
    @Update("UPDATE storage_policy " +
            "   SET is_default = false, updated_at = NOW() " +
            " WHERE org_id = #{orgId} " +
            "   AND is_default = true " +
            "   AND deleted_at IS NULL " +
            "   AND ((workspace_id IS NULL AND #{wsId,jdbcType=BIGINT} IS NULL) " +
            "        OR workspace_id = #{wsId,jdbcType=BIGINT})")
    int clearDefaultInScope(@Param("orgId") Long orgId, @Param("wsId") Long wsId);
}
