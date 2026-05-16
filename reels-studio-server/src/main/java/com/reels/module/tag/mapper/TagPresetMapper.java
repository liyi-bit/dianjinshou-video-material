package com.reels.module.tag.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.module.tag.entity.TagLibrary;
import com.reels.module.tag.entity.TagPreset;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface TagPresetMapper {

    // ── tag_library ──

    /** 当前工作区的默认标签库(取第一条;不存在时自动创建) */
    @TenantScoped(table = "tag_library", force = true)
    @Select("""
            SELECT id, org_id AS orgId, workspace_id AS workspaceId,
                   name, description, is_deleted AS isDeleted,
                   created_by AS createdBy, created_at AS createdAt, updated_at AS updatedAt
              FROM tag_library
             WHERE is_deleted = FALSE
             ORDER BY id ASC
             LIMIT 1
            """)
    TagLibrary findDefaultLibrary();

    @Insert("""
            INSERT INTO tag_library (org_id, workspace_id, name, description, created_by)
            VALUES (#{orgId}, #{workspaceId}, #{name}, #{description}, #{createdBy})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertLibrary(TagLibrary lib);

    // ── tag_preset ──

    /** 列出指定标签库下所有预设标签,按 category 分组、usage_count 降序 */
    @Select("""
            SELECT id, tag_library_id AS tagLibraryId, org_id AS orgId, workspace_id AS workspaceId,
                   name, category, color, sort_order AS sortOrder, usage_count AS usageCount,
                   created_at AS createdAt
              FROM tag_preset
             WHERE tag_library_id = #{libraryId}
             ORDER BY category NULLS LAST, usage_count DESC, sort_order ASC, id ASC
            """)
    List<TagPreset> listByLibrary(@Param("libraryId") Long libraryId);

    @Select("""
            SELECT id, tag_library_id AS tagLibraryId, org_id AS orgId, workspace_id AS workspaceId,
                   name, category, color, sort_order AS sortOrder, usage_count AS usageCount,
                   created_at AS createdAt
              FROM tag_preset
             WHERE id = #{id}
            """)
    TagPreset findById(@Param("id") Long id);

    @Select("""
            SELECT id FROM tag_preset
             WHERE tag_library_id = #{libraryId} AND name = #{name}
            """)
    Long findIdByLibraryAndName(@Param("libraryId") Long libraryId, @Param("name") String name);

    @Insert("""
            INSERT INTO tag_preset (tag_library_id, org_id, workspace_id, name, category, color, sort_order)
            VALUES (#{tagLibraryId}, #{orgId}, #{workspaceId}, #{name}, #{category}, #{color}, #{sortOrder})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(TagPreset preset);

    @Update("""
            UPDATE tag_preset SET
                name       = COALESCE(#{name},      name),
                category   = COALESCE(#{category},   category),
                color      = COALESCE(#{color},      color),
                sort_order = COALESCE(#{sortOrder},  sort_order)
             WHERE id = #{id}
            """)
    int update(TagPreset preset);

    @Delete("DELETE FROM tag_preset WHERE id = #{id}")
    int delete(@Param("id") Long id);

    /** 增加指定标签名的 usage_count(按 library + name) */
    @Update("""
            UPDATE tag_preset SET usage_count = usage_count + #{delta}
             WHERE tag_library_id = #{libraryId} AND name = #{name}
            """)
    int addUsageCount(@Param("libraryId") Long libraryId,
                      @Param("name") String name,
                      @Param("delta") int delta);
}
