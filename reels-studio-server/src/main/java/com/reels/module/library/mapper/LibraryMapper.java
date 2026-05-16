package com.reels.module.library.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.module.library.entity.Library;
import com.reels.module.library.entity.LibraryStatsView;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface LibraryMapper {

    /**
     * 当前工作区的全部 library(租户双字段自动注入 + is_deleted 过滤)。
     * 关联 user_account 拿创建者名字。
     */
    @TenantScoped(table = "library", force = true)
    @Select("""
            SELECT library.id            AS id,
                   library.library_id    AS libraryId,
                   library.org_id        AS orgId,
                   library.workspace_id  AS workspaceId,
                   library.name          AS name,
                   library.description   AS description,
                   library.team_group_id AS teamGroupId,
                   library.access_type   AS accessType,
                   library.created_by    AS createdBy,
                   ua.display_name       AS creatorName,
                   library.is_deleted    AS isDeleted,
                   library.created_at    AS createdAt,
                   library.updated_at    AS updatedAt
              FROM library
              LEFT JOIN user_account ua ON ua.id = library.created_by
             WHERE library.is_deleted = FALSE
             ORDER BY library.id ASC
            """)
    List<Library> listCurrent();

    /**
     * 按 id 查单个 library(租户双字段自动注入)。
     * 越权命中别人的 library.id 时返回 null → Service 转成 404。
     */
    @TenantScoped(table = "library", force = true)
    @Select("""
            SELECT library.id            AS id,
                   library.library_id    AS libraryId,
                   library.org_id        AS orgId,
                   library.workspace_id  AS workspaceId,
                   library.name          AS name,
                   library.description   AS description,
                   library.team_group_id AS teamGroupId,
                   library.access_type   AS accessType,
                   library.created_by    AS createdBy,
                   ua.display_name       AS creatorName,
                   library.is_deleted    AS isDeleted,
                   library.created_at    AS createdAt,
                   library.updated_at    AS updatedAt
              FROM library
              LEFT JOIN user_account ua ON ua.id = library.created_by
             WHERE library.id = #{id}
               AND library.is_deleted = FALSE
            """)
    Library findById(@Param("id") Long id);

    @Insert("""
            INSERT INTO library
                (library_id, org_id, workspace_id, name, description,
                 team_group_id, access_type, created_by)
            VALUES
                (#{libraryId}, #{orgId}, #{workspaceId}, #{name}, #{description},
                 #{teamGroupId}, #{accessType}, #{createdBy})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(Library lib);

    /**
     * 只更新传入的非 null 字段(动态 SQL 用 XML 更清爽,这里用 COALESCE 速通 M1)。
     * 注意:不手写 org_id/workspace_id 条件,交给 TenantSqlRewriter... **但 UPDATE 不被改写**,
     * 所以 Service 先 findById 校验一次再 update,确保租户隔离。
     */
    @Update("""
            UPDATE library SET
                name          = COALESCE(#{name},          name),
                description   = COALESCE(#{description},   description),
                team_group_id = COALESCE(#{teamGroupId},   team_group_id),
                access_type   = COALESCE(#{accessType},    access_type),
                updated_at    = NOW()
             WHERE id = #{id}
               AND is_deleted = FALSE
            """)
    int updatePartial(Library lib);

    /**
     * 软删:library 本身 is_deleted=TRUE。
     * Service 层级联软删 folder 和 asset。
     */
    @Update("UPDATE library SET is_deleted = TRUE, updated_at = NOW() WHERE id = #{id}")
    int softDelete(@Param("id") Long id);

    /**
     * 级联软删该 library 下所有 folder。
     */
    @Update("UPDATE folder SET is_deleted = TRUE, updated_at = NOW() WHERE library_id = #{libraryId}")
    int cascadeSoftDeleteFolders(@Param("libraryId") Long libraryId);

    /**
     * 级联软删该 library 下所有 asset。
     */
    @Update("UPDATE asset SET is_deleted = TRUE, updated_at = NOW() WHERE library_id = #{libraryId}")
    int cascadeSoftDeleteAssets(@Param("libraryId") Long libraryId);

    /**
     * library 统计:assetCount / totalSize / folderCount / lastUpdatedAt。
     * 调用前 Service 层已经 findById 过一次,确认 libraryId 属于当前租户。
     */
    @Select("""
            SELECT COALESCE(ac.cnt, 0)       AS assetCount,
                   COALESCE(ac.total_size,0) AS totalSize,
                   COALESCE(fc.cnt, 0)       AS folderCount,
                   ac.last_at                AS lastUpdatedAt
              FROM (SELECT COUNT(*) AS cnt,
                           COALESCE(SUM(file_size), 0) AS total_size,
                           MAX(updated_at) AS last_at
                      FROM asset
                     WHERE library_id = #{libraryId}
                       AND is_deleted = FALSE) ac
              CROSS JOIN
                   (SELECT COUNT(*) AS cnt
                      FROM folder
                     WHERE library_id = #{libraryId}
                       AND is_deleted = FALSE) fc
            """)
    LibraryStatsView statsOf(@Param("libraryId") Long libraryId);
}
