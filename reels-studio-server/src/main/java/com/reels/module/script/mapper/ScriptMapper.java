package com.reels.module.script.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.module.script.entity.ScriptRow;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * M2-002 script mapper。
 *
 * SELECT 走 @TenantScoped(table="script"),拦截器自动追加
 *   script.org_id = ? AND script.workspace_id = ?。
 * UPDATE 不被拦截器改写,手写 WHERE org_id+workspace_id 兜底。
 *
 * shots_json 以 text 传递(PG JSONB ↔ text),service 层解析。
 */
@Mapper
public interface ScriptMapper {

    @TenantScoped(table = "s", force = true)
    @Select("<script>" +
            "SELECT s.id, s.script_id, s.org_id, s.workspace_id, s.library_id, " +
            "       s.title, s.status, s.category, s.template_key, s.current_version, " +
            "       s.shots_json::text AS shots_json, " +
            "       s.shot_previews::text AS shot_previews, " +
            "       s.shot_count, s.word_count, s.total_duration, " +
            "       s.is_deleted, s.created_by, s.created_at, s.updated_at, " +
            "       ua.display_name AS created_by_name " +
            "  FROM script s " +
            "  LEFT JOIN user_account ua ON ua.id = s.created_by " +
            " WHERE s.is_deleted = FALSE " +
            "   <if test='status != null and status != \"\"'>AND s.status = #{status}</if>" +
            "   <if test='creatorId != null'>AND s.created_by = #{creatorId}</if>" +
            "   <if test='category != null and category != \"\"'>AND s.category = #{category}</if>" +
            "   <if test='keyword != null and keyword != \"\"'>" +
            "     AND s.title ILIKE CONCAT('%', #{keyword}, '%')" +
            "   </if>" +
            "   <if test='createdAfter != null'>AND s.created_at::date >= #{createdAfter}</if>" +
            "   <if test='createdBefore != null'>AND s.created_at::date &lt;= #{createdBefore}</if>" +
            " ORDER BY " +
            "   <choose>" +
            "     <when test='sort == \"updatedAt:asc\"'>s.updated_at ASC</when>" +
            "     <when test='sort == \"createdAt:desc\"'>s.created_at DESC</when>" +
            "     <when test='sort == \"createdAt:asc\"'>s.created_at ASC</when>" +
            "     <when test='sort == \"title:asc\"'>s.title ASC</when>" +
            "     <when test='sort == \"title:desc\"'>s.title DESC</when>" +
            "     <otherwise>s.updated_at DESC</otherwise>" +
            "   </choose>" +
            " LIMIT #{limit} OFFSET #{offset}" +
            "</script>")
    List<ScriptRow> listByQuery(@Param("status") String status,
                                @Param("creatorId") Long creatorId,
                                @Param("category") String category,
                                @Param("keyword") String keyword,
                                @Param("createdAfter") java.time.LocalDate createdAfter,
                                @Param("createdBefore") java.time.LocalDate createdBefore,
                                @Param("sort") String sort,
                                @Param("offset") int offset,
                                @Param("limit") int limit);

    @TenantScoped(table = "s", force = true)
    @Select("<script>" +
            "SELECT COUNT(*) FROM script s " +
            " WHERE s.is_deleted = FALSE " +
            "   <if test='status != null and status != \"\"'>AND s.status = #{status}</if>" +
            "   <if test='creatorId != null'>AND s.created_by = #{creatorId}</if>" +
            "   <if test='category != null and category != \"\"'>AND s.category = #{category}</if>" +
            "   <if test='keyword != null and keyword != \"\"'>" +
            "     AND s.title ILIKE CONCAT('%', #{keyword}, '%')" +
            "   </if>" +
            "   <if test='createdAfter != null'>AND s.created_at::date >= #{createdAfter}</if>" +
            "   <if test='createdBefore != null'>AND s.created_at::date &lt;= #{createdBefore}</if>" +
            "</script>")
    long countByQuery(@Param("status") String status,
                      @Param("creatorId") Long creatorId,
                      @Param("category") String category,
                      @Param("keyword") String keyword,
                      @Param("createdAfter") java.time.LocalDate createdAfter,
                      @Param("createdBefore") java.time.LocalDate createdBefore);

    @TenantScoped(table = "s", force = true)
    @Select("SELECT s.id, s.script_id, s.org_id, s.workspace_id, s.library_id, " +
            "       s.title, s.status, s.category, s.template_key, s.current_version, " +
            "       s.shots_json::text AS shots_json, " +
            "       s.shot_previews::text AS shot_previews, " +
            "       s.shot_count, s.word_count, s.total_duration, " +
            "       s.is_deleted, s.created_by, s.created_at, s.updated_at, " +
            "       ua.display_name AS created_by_name " +
            "  FROM script s " +
            "  LEFT JOIN user_account ua ON ua.id = s.created_by " +
            " WHERE s.id = #{id} AND s.is_deleted = FALSE")
    ScriptRow findById(@Param("id") Long id);

    @Insert("INSERT INTO script " +
            "  (script_id, org_id, workspace_id, library_id, title, status, category, " +
            "   template_key, current_version, shots_json, shot_count, word_count, " +
            "   total_duration, created_by) " +
            "VALUES (#{scriptId}, #{orgId}, #{workspaceId}, #{libraryId,jdbcType=BIGINT}, " +
            "        #{title}, #{status}, #{category,jdbcType=VARCHAR}, " +
            "        #{templateKey,jdbcType=VARCHAR}, #{currentVersion}, " +
            "        #{shotsJson}::jsonb, #{shotCount}, #{wordCount}, #{totalDuration}, " +
            "        #{createdBy})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ScriptRow row);

    @Update("UPDATE script " +
            "   SET title = #{title}, " +
            "       shots_json = #{shotsJson}::jsonb, " +
            "       category = #{category,jdbcType=VARCHAR}, " +
            "       current_version = #{currentVersion}, " +
            "       shot_count = #{shotCount}, " +
            "       word_count = #{wordCount}, " +
            "       total_duration = #{totalDuration}, " +
            "       updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND is_deleted = FALSE")
    int updateBody(ScriptRow row);

    @Update("UPDATE script " +
            "   SET shot_previews = #{shotPreviews}::jsonb, " +
            "       updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND is_deleted = FALSE")
    int updateShotPreviews(@Param("id") Long id,
                           @Param("orgId") Long orgId,
                           @Param("workspaceId") Long workspaceId,
                           @Param("shotPreviews") String shotPreviewsJson);

    /**
     * V43 · 免登录公开代理端点用:只读 shot_previews,不做租户过滤
     * (代理本身就是让所有 IP/站点匿名访问预览图,无需校验调用方)。
     */
    @Select("SELECT shot_previews::text FROM script " +
            " WHERE id = #{id} AND is_deleted = FALSE")
    String findShotPreviewsJsonRaw(@Param("id") Long id);

    @Update("UPDATE script " +
            "   SET status = #{status}, " +
            "       current_version = #{version}, " +
            "       updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND is_deleted = FALSE")
    int updateStatus(@Param("id") Long id,
                     @Param("orgId") Long orgId,
                     @Param("workspaceId") Long workspaceId,
                     @Param("status") String status,
                     @Param("version") String version);

    @Update("UPDATE script " +
            "   SET is_deleted = TRUE, updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND is_deleted = FALSE")
    int softDelete(@Param("id") Long id,
                   @Param("orgId") Long orgId,
                   @Param("workspaceId") Long workspaceId);
}
