package com.reels.module.review.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.module.review.entity.ReviewRow;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * M2-007 review 主表 mapper。
 *
 * SELECT 走 @TenantScoped(table="r", force=true),拦截器自动追加
 *   r.org_id = ? AND r.workspace_id = ?。super admin 也受隔离(沿用 M1-015 fix)。
 *
 * UPDATE 不被拦截器改写,手写 WHERE org_id+workspace_id 兜底。
 */
@Mapper
public interface ReviewMapper {

    @TenantScoped(table = "r", force = true)
    @Select("<script>" +
            "SELECT r.id, r.review_id, r.org_id, r.workspace_id, " +
            "       r.target_type, r.target_id, r.target_version, " +
            "       r.submitter_id, r.reviewer_id, r.urgency, r.note, " +
            "       r.status, r.verdict, r.summary, r.score, " +
            "       r.resolved_comments, r.total_comments, " +
            "       r.is_deleted, r.created_at, r.updated_at, r.resolved_at, " +
            "       us.display_name AS submitter_name, " +
            "       ur.display_name AS reviewer_name, " +
            "       CASE WHEN r.target_type='script' THEN s.title " +
            "            WHEN r.target_type='final'  THEN f.title " +
            "            ELSE NULL END AS target_title " +
            "  FROM review r " +
            "  LEFT JOIN user_account us ON us.id = r.submitter_id " +
            "  LEFT JOIN user_account ur ON ur.id = r.reviewer_id " +
            "  LEFT JOIN script s ON s.id = r.target_id AND r.target_type='script' " +
            "  LEFT JOIN finals f ON f.id = r.target_id AND r.target_type='final' " +
            " WHERE r.is_deleted = FALSE " +
            "   <if test='status != null and status != \"\"'>AND r.status = #{status}</if>" +
            "   <if test='targetType != null and targetType != \"\"'>AND r.target_type = #{targetType}</if>" +
            "   <if test='urgency != null and urgency != \"\"'>AND r.urgency = #{urgency}</if>" +
            "   <if test='submitterId != null'>AND r.submitter_id = #{submitterId}</if>" +
            "   <if test='reviewerId != null'>AND r.reviewer_id = #{reviewerId}</if>" +
            "   <if test='involvedUserId != null'>AND (r.submitter_id = #{involvedUserId} OR r.reviewer_id = #{involvedUserId})</if>" +
            "   <if test='createdAfter != null'>AND r.created_at::date >= #{createdAfter}</if>" +
            "   <if test='createdBefore != null'>AND r.created_at::date &lt;= #{createdBefore}</if>" +
            " ORDER BY " +
            "   <choose>" +
            "     <when test='sort == \"createdAt:desc\"'>r.created_at DESC</when>" +
            "     <when test='sort == \"updatedAt:desc\"'>r.updated_at DESC</when>" +
            "     <otherwise>" +
            "       CASE r.urgency WHEN 'high' THEN 1 WHEN 'normal' THEN 2 WHEN 'low' THEN 3 ELSE 9 END ASC, " +
            "       r.created_at ASC" +
            "     </otherwise>" +
            "   </choose>" +
            " LIMIT #{limit} OFFSET #{offset}" +
            "</script>")
    List<ReviewRow> listByQuery(@Param("status") String status,
                                @Param("targetType") String targetType,
                                @Param("urgency") String urgency,
                                @Param("submitterId") Long submitterId,
                                @Param("reviewerId") Long reviewerId,
                                @Param("involvedUserId") Long involvedUserId,
                                @Param("createdAfter") java.time.LocalDate createdAfter,
                                @Param("createdBefore") java.time.LocalDate createdBefore,
                                @Param("sort") String sort,
                                @Param("offset") int offset,
                                @Param("limit") int limit);

    @TenantScoped(table = "r", force = true)
    @Select("<script>" +
            "SELECT COUNT(*) FROM review r " +
            " WHERE r.is_deleted = FALSE " +
            "   <if test='status != null and status != \"\"'>AND r.status = #{status}</if>" +
            "   <if test='targetType != null and targetType != \"\"'>AND r.target_type = #{targetType}</if>" +
            "   <if test='urgency != null and urgency != \"\"'>AND r.urgency = #{urgency}</if>" +
            "   <if test='submitterId != null'>AND r.submitter_id = #{submitterId}</if>" +
            "   <if test='reviewerId != null'>AND r.reviewer_id = #{reviewerId}</if>" +
            "   <if test='involvedUserId != null'>AND (r.submitter_id = #{involvedUserId} OR r.reviewer_id = #{involvedUserId})</if>" +
            "   <if test='createdAfter != null'>AND r.created_at::date >= #{createdAfter}</if>" +
            "   <if test='createdBefore != null'>AND r.created_at::date &lt;= #{createdBefore}</if>" +
            "</script>")
    long countByQuery(@Param("status") String status,
                      @Param("targetType") String targetType,
                      @Param("urgency") String urgency,
                      @Param("submitterId") Long submitterId,
                      @Param("reviewerId") Long reviewerId,
                      @Param("involvedUserId") Long involvedUserId,
                      @Param("createdAfter") java.time.LocalDate createdAfter,
                      @Param("createdBefore") java.time.LocalDate createdBefore);

    @TenantScoped(table = "r", force = true)
    @Select("SELECT r.id, r.review_id, r.org_id, r.workspace_id, " +
            "       r.target_type, r.target_id, r.target_version, " +
            "       r.submitter_id, r.reviewer_id, r.urgency, r.note, " +
            "       r.status, r.verdict, r.summary, r.score, " +
            "       r.resolved_comments, r.total_comments, " +
            "       r.is_deleted, r.created_at, r.updated_at, r.resolved_at, " +
            "       us.display_name AS submitter_name, " +
            "       ur.display_name AS reviewer_name, " +
            "       CASE WHEN r.target_type='script' THEN s.title " +
            "            WHEN r.target_type='final'  THEN f.title " +
            "            ELSE NULL END AS target_title " +
            "  FROM review r " +
            "  LEFT JOIN user_account us ON us.id = r.submitter_id " +
            "  LEFT JOIN user_account ur ON ur.id = r.reviewer_id " +
            "  LEFT JOIN script s ON s.id = r.target_id AND r.target_type='script' " +
            "  LEFT JOIN finals f ON f.id = r.target_id AND r.target_type='final' " +
            " WHERE r.id = #{id} AND r.is_deleted = FALSE")
    ReviewRow findById(@Param("id") Long id);

    /**
     * UX-03 neighbors · 用 window function 取同 workspace + 同 target_type
     * 按 urgency(high>normal>low) + created_at ASC 排序的 prev/next id。
     *
     * 不走 @TenantScoped(需要显式传 workspaceId/orgId 才能 CTE 过滤),手写 WHERE。
     */
    @Select("WITH ordered AS (" +
            "  SELECT id, review_id, " +
            "         LAG(id)         OVER w AS prev_id, " +
            "         LAG(review_id)  OVER w AS prev_review_id, " +
            "         LEAD(id)        OVER w AS next_id, " +
            "         LEAD(review_id) OVER w AS next_review_id " +
            "    FROM review " +
            "   WHERE workspace_id = #{workspaceId} " +
            "     AND org_id = #{orgId} " +
            "     AND target_type = #{targetType} " +
            "     AND is_deleted = FALSE " +
            "  WINDOW w AS (ORDER BY " +
            "    CASE urgency WHEN 'high' THEN 1 WHEN 'normal' THEN 2 ELSE 3 END, " +
            "    created_at ASC, id ASC)" +
            ") " +
            "SELECT prev_id, prev_review_id, next_id, next_review_id " +
            "  FROM ordered WHERE id = #{id}")
    java.util.Map<String, Object> findNeighbors(@Param("id") Long id,
                                                @Param("orgId") Long orgId,
                                                @Param("workspaceId") Long workspaceId,
                                                @Param("targetType") String targetType);

    @Insert("INSERT INTO review " +
            "  (review_id, org_id, workspace_id, target_type, target_id, target_version, " +
            "   submitter_id, reviewer_id, urgency, note, status) " +
            "VALUES (#{reviewId}, #{orgId}, #{workspaceId}, #{targetType}, #{targetId}, " +
            "        #{targetVersion,jdbcType=VARCHAR}, #{submitterId}, " +
            "        #{reviewerId,jdbcType=BIGINT}, #{urgency}, #{note,jdbcType=VARCHAR}, #{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ReviewRow row);

    @Update("UPDATE review " +
            "   SET status = #{status}, updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND is_deleted = FALSE")
    int updateStatus(@Param("id") Long id,
                     @Param("orgId") Long orgId,
                     @Param("workspaceId") Long workspaceId,
                     @Param("status") String status);

    /** 任务 G · 自指派 reviewer · 仅当 reviewer_id 为空时生效,避免抢占 */
    @Update("UPDATE review " +
            "   SET reviewer_id = #{reviewerId}, updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND reviewer_id IS NULL " +
            "   AND is_deleted = FALSE")
    int assignReviewerIfAbsent(@Param("id") Long id,
                               @Param("orgId") Long orgId,
                               @Param("workspaceId") Long workspaceId,
                               @Param("reviewerId") Long reviewerId);

    @Update("UPDATE review " +
            "   SET status = #{status}, " +
            "       verdict = #{verdict}, " +
            "       summary = #{summary,jdbcType=VARCHAR}, " +
            "       score = #{score,jdbcType=SMALLINT}, " +
            "       resolved_comments = #{resolvedComments}, " +
            "       total_comments = #{totalComments}, " +
            "       resolved_at = NOW(), " +
            "       updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND is_deleted = FALSE")
    int updateVerdict(@Param("id") Long id,
                      @Param("orgId") Long orgId,
                      @Param("workspaceId") Long workspaceId,
                      @Param("status") String status,
                      @Param("verdict") String verdict,
                      @Param("summary") String summary,
                      @Param("score") Integer score,
                      @Param("resolvedComments") int resolvedComments,
                      @Param("totalComments") int totalComments);

    /**
     * 改造 11:查同 target 的"上一次 rejected"评审 —— 用于详情页顶部"上次退回原因"横幅。
     * 排除当前记录自身;按 resolved_at DESC 取最新一条 rejected。
     */
    @TenantScoped(table = "r", force = true)
    @Select("SELECT r.summary           AS reason, " +
            "       r.target_version    AS version, " +
            "       r.resolved_at       AS resolved_at, " +
            "       ur.display_name     AS reviewer_name " +
            "  FROM review r " +
            "  LEFT JOIN user_account ur ON ur.id = r.reviewer_id " +
            " WHERE r.target_type = #{targetType} " +
            "   AND r.target_id   = #{targetId} " +
            "   AND r.id         <> #{excludeId} " +
            "   AND r.verdict     = 'rejected' " +
            "   AND r.is_deleted  = FALSE " +
            " ORDER BY r.resolved_at DESC NULLS LAST " +
            " LIMIT 1")
    java.util.Map<String, Object> findLastRejected(@Param("targetType") String targetType,
                                                   @Param("targetId") Long targetId,
                                                   @Param("excludeId") Long excludeId);
}
