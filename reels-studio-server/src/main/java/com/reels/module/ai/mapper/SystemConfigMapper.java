package com.reels.module.ai.mapper;

import com.reels.module.ai.entity.SystemConfig;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * V6 · system_config workspace 级 KV。
 *
 * <p>M1-Sprint3 首用 key:{@code default-analysis-level}(P0|P1|P2,默认 P1)。
 * SELECT 会被 TenantSqlRewriter 追加 org_id/workspace_id 条件。</p>
 */
@Mapper
public interface SystemConfigMapper {

    @Select("""
            SELECT id, org_id, workspace_id, config_key, config_value,
                   updated_by, updated_at, created_at
              FROM system_config
             WHERE config_key = #{key}
             LIMIT 1
            """)
    SystemConfig findByKey(@Param("key") String key);

    /** INSERT 不被改写,org_id/workspace_id 由 Service 填。 */
    @Insert("""
            INSERT INTO system_config (org_id, workspace_id, config_key, config_value, updated_by)
            VALUES (#{orgId}, #{workspaceId}, #{configKey}, #{configValue}, #{updatedBy})
            ON CONFLICT (workspace_id, config_key)
            DO UPDATE SET config_value = EXCLUDED.config_value,
                          updated_by  = EXCLUDED.updated_by,
                          updated_at  = NOW()
            """)
    int upsert(SystemConfig row);

    /** 只更新 value(已存在的 key),不会动 org_id/workspace_id。 */
    @Update("""
            UPDATE system_config
               SET config_value = #{value},
                   updated_by   = #{updatedBy},
                   updated_at   = NOW()
             WHERE config_key = #{key}
            """)
    int updateValue(@Param("key") String key,
                    @Param("value") String value,
                    @Param("updatedBy") Long updatedBy);
}
