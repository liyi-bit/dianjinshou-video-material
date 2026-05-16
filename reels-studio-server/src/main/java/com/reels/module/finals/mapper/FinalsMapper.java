package com.reels.module.finals.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.module.finals.entity.FinalsRow;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * M2-011 finals mapper。
 *
 * SELECT 走 @TenantScoped(table="f", force=true),拦截器自动追加
 *   f.org_id = ? AND f.workspace_id = ?(super admin 也受隔离 · 沿用 M1-015 fix)。
 * UPDATE / DELETE 手写 WHERE org_id+workspace_id 兜底。
 */
@Mapper
public interface FinalsMapper {

    @TenantScoped(table = "f", force = true)
    @Select("<script>" +
            "SELECT f.id, f.final_id, f.org_id, f.workspace_id, f.title, f.description, " +
            "       f.script_id, f.script_version, f.video_asset_id, f.cover_asset_id, " +
            "       f.duration_seconds, f.status, f.current_review_id, " +
            "       f.published_at, f.publish_count, " +
            "       f.is_deleted, f.created_by, f.created_at, f.updated_at, " +
            "       ua.display_name AS created_by_name, " +
            "       s.title AS script_title, " +
            "       rv.score AS latest_review_score " +
            "  FROM finals f " +
            "  LEFT JOIN user_account ua ON ua.id = f.created_by " +
            "  LEFT JOIN script s ON s.id = f.script_id " +
            "  LEFT JOIN review rv ON rv.id = f.current_review_id AND rv.is_deleted = FALSE " +
            " WHERE f.is_deleted = FALSE " +
            "   <if test='status != null and status != \"\"'>AND f.status = #{status}</if>" +
            "   <if test='scriptId != null'>AND f.script_id = #{scriptId}</if>" +
            "   <if test='creatorId != null'>AND f.created_by = #{creatorId}</if>" +
            "   <if test='keyword != null and keyword != \"\"'>" +
            "     AND f.title ILIKE CONCAT('%', #{keyword}, '%')" +
            "   </if>" +
            "   <if test='createdAfter != null'>AND f.created_at::date >= #{createdAfter}</if>" +
            "   <if test='createdBefore != null'>AND f.created_at::date &lt;= #{createdBefore}</if>" +
            " ORDER BY " +
            "   <choose>" +
            "     <when test='sort == \"updatedAt:asc\"'>f.updated_at ASC</when>" +
            "     <when test='sort == \"createdAt:desc\"'>f.created_at DESC</when>" +
            "     <when test='sort == \"createdAt:asc\"'>f.created_at ASC</when>" +
            "     <when test='sort == \"title:asc\"'>f.title ASC</when>" +
            "     <when test='sort == \"title:desc\"'>f.title DESC</when>" +
            "     <otherwise>f.updated_at DESC</otherwise>" +
            "   </choose>" +
            " LIMIT #{limit} OFFSET #{offset}" +
            "</script>")
    List<FinalsRow> listByQuery(@Param("status") String status,
                                @Param("scriptId") Long scriptId,
                                @Param("creatorId") Long creatorId,
                                @Param("keyword") String keyword,
                                @Param("createdAfter") java.time.LocalDate createdAfter,
                                @Param("createdBefore") java.time.LocalDate createdBefore,
                                @Param("sort") String sort,
                                @Param("offset") int offset,
                                @Param("limit") int limit);

    @TenantScoped(table = "f", force = true)
    @Select("<script>" +
            "SELECT COUNT(*) FROM finals f " +
            " WHERE f.is_deleted = FALSE " +
            "   <if test='status != null and status != \"\"'>AND f.status = #{status}</if>" +
            "   <if test='scriptId != null'>AND f.script_id = #{scriptId}</if>" +
            "   <if test='creatorId != null'>AND f.created_by = #{creatorId}</if>" +
            "   <if test='keyword != null and keyword != \"\"'>" +
            "     AND f.title ILIKE CONCAT('%', #{keyword}, '%')" +
            "   </if>" +
            "   <if test='createdAfter != null'>AND f.created_at::date >= #{createdAfter}</if>" +
            "   <if test='createdBefore != null'>AND f.created_at::date &lt;= #{createdBefore}</if>" +
            "</script>")
    long countByQuery(@Param("status") String status,
                      @Param("scriptId") Long scriptId,
                      @Param("creatorId") Long creatorId,
                      @Param("keyword") String keyword,
                      @Param("createdAfter") java.time.LocalDate createdAfter,
                      @Param("createdBefore") java.time.LocalDate createdBefore);

    @TenantScoped(table = "f", force = true)
    @Select("SELECT f.id, f.final_id, f.org_id, f.workspace_id, f.title, f.description, " +
            "       f.script_id, f.script_version, f.video_asset_id, f.cover_asset_id, " +
            "       f.duration_seconds, f.status, f.current_review_id, " +
            "       f.published_at, f.publish_count, " +
            "       f.is_deleted, f.created_by, f.created_at, f.updated_at, " +
            "       ua.display_name AS created_by_name, " +
            "       s.title AS script_title, " +
            "       rv.score AS latest_review_score " +
            "  FROM finals f " +
            "  LEFT JOIN user_account ua ON ua.id = f.created_by " +
            "  LEFT JOIN script s ON s.id = f.script_id " +
            "  LEFT JOIN review rv ON rv.id = f.current_review_id AND rv.is_deleted = FALSE " +
            " WHERE f.id = #{id} AND f.is_deleted = FALSE")
    FinalsRow findById(@Param("id") Long id);

    @Insert("INSERT INTO finals " +
            "  (final_id, org_id, workspace_id, title, description, " +
            "   script_id, script_version, video_asset_id, cover_asset_id, duration_seconds, " +
            "   status, created_by) " +
            "VALUES (#{finalId}, #{orgId}, #{workspaceId}, #{title}, #{description,jdbcType=VARCHAR}, " +
            "        #{scriptId,jdbcType=BIGINT}, #{scriptVersion,jdbcType=VARCHAR}, " +
            "        #{videoAssetId}, #{coverAssetId,jdbcType=BIGINT}, #{durationSeconds,jdbcType=INTEGER}, " +
            "        #{status}, #{createdBy})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(FinalsRow row);

    @Update("UPDATE finals " +
            "   SET title = #{title}, " +
            "       description = #{description,jdbcType=VARCHAR}, " +
            "       cover_asset_id = #{coverAssetId,jdbcType=BIGINT}, " +
            "       status = #{status}, " +
            "       updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND is_deleted = FALSE")
    int updateMeta(FinalsRow row);

    @Update("UPDATE finals " +
            "   SET status = #{status}, " +
            "       current_review_id = #{currentReviewId,jdbcType=BIGINT}, " +
            "       updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND is_deleted = FALSE")
    int updateStatus(@Param("id") Long id,
                     @Param("orgId") Long orgId,
                     @Param("workspaceId") Long workspaceId,
                     @Param("status") String status,
                     @Param("currentReviewId") Long currentReviewId);

    @Update("UPDATE finals " +
            "   SET is_deleted = TRUE, updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND is_deleted = FALSE")
    int softDelete(@Param("id") Long id,
                   @Param("orgId") Long orgId,
                   @Param("workspaceId") Long workspaceId);
}
