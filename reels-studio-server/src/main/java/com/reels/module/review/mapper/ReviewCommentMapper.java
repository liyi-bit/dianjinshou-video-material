package com.reels.module.review.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.common.typehandler.LongListTypeHandler;
import com.reels.module.review.entity.ReviewCommentRow;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * M2-007 review_comment mapper。
 *
 * mentioned_user_ids 是 PG BIGINT[],走 LongListTypeHandler。
 * SELECT 走 @TenantScoped(table="rc", force=true)。
 */
@Mapper
public interface ReviewCommentMapper {

    @TenantScoped(table = "rc", force = true)
    @Select("SELECT rc.id, rc.review_id, rc.org_id, rc.workspace_id, " +
            "       rc.parent_comment_id, rc.shot_index, rc.timestamp_seconds, " +
            "       rc.severity, rc.content, rc.mentioned_user_ids, " +
            "       rc.resolved, rc.resolved_at, rc.resolved_by, " +
            "       rc.author_id, rc.is_deleted, rc.created_at, rc.updated_at, " +
            "       ua.display_name AS author_name " +
            "  FROM review_comment rc " +
            "  LEFT JOIN user_account ua ON ua.id = rc.author_id " +
            " WHERE rc.review_id = #{reviewId} AND rc.is_deleted = FALSE " +
            " ORDER BY rc.created_at ASC")
    @Results(id = "commentRowMap", value = {
        @Result(column = "id", property = "id"),
        @Result(column = "review_id", property = "reviewId"),
        @Result(column = "org_id", property = "orgId"),
        @Result(column = "workspace_id", property = "workspaceId"),
        @Result(column = "parent_comment_id", property = "parentCommentId"),
        @Result(column = "shot_index", property = "shotIndex"),
        @Result(column = "timestamp_seconds", property = "timestampSeconds"),
        @Result(column = "severity", property = "severity"),
        @Result(column = "content", property = "content"),
        @Result(column = "mentioned_user_ids", property = "mentionedUserIds",
                typeHandler = LongListTypeHandler.class),
        @Result(column = "resolved", property = "resolved"),
        @Result(column = "resolved_at", property = "resolvedAt"),
        @Result(column = "resolved_by", property = "resolvedBy"),
        @Result(column = "author_id", property = "authorId"),
        @Result(column = "is_deleted", property = "isDeleted"),
        @Result(column = "created_at", property = "createdAt"),
        @Result(column = "updated_at", property = "updatedAt"),
        @Result(column = "author_name", property = "authorName")
    })
    List<ReviewCommentRow> listByReviewId(@Param("reviewId") Long reviewId);

    @TenantScoped(table = "rc", force = true)
    @Select("SELECT rc.id, rc.review_id, rc.org_id, rc.workspace_id, " +
            "       rc.parent_comment_id, rc.shot_index, rc.timestamp_seconds, " +
            "       rc.severity, rc.content, rc.mentioned_user_ids, " +
            "       rc.resolved, rc.resolved_at, rc.resolved_by, " +
            "       rc.author_id, rc.is_deleted, rc.created_at, rc.updated_at, " +
            "       ua.display_name AS author_name " +
            "  FROM review_comment rc " +
            "  LEFT JOIN user_account ua ON ua.id = rc.author_id " +
            " WHERE rc.id = #{id} AND rc.is_deleted = FALSE")
    @org.apache.ibatis.annotations.ResultMap("commentRowMap")
    ReviewCommentRow findById(@Param("id") Long id);

    @Insert("INSERT INTO review_comment " +
            "  (review_id, org_id, workspace_id, parent_comment_id, " +
            "   shot_index, timestamp_seconds, severity, content, mentioned_user_ids, author_id) " +
            "VALUES (#{reviewId}, #{orgId}, #{workspaceId}, " +
            "        #{parentCommentId,jdbcType=BIGINT}, " +
            "        #{shotIndex,jdbcType=INTEGER}, " +
            "        #{timestampSeconds,jdbcType=NUMERIC}, " +
            "        #{severity}, #{content}, " +
            "        #{mentionedUserIds,jdbcType=ARRAY,typeHandler=com.reels.common.typehandler.LongListTypeHandler}, " +
            "        #{authorId})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ReviewCommentRow row);

    @Update("UPDATE review_comment " +
            "   SET content = #{content}, " +
            "       severity = #{severity}, " +
            "       mentioned_user_ids = #{mentionedUserIds,jdbcType=ARRAY,typeHandler=com.reels.common.typehandler.LongListTypeHandler}, " +
            "       updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND is_deleted = FALSE")
    int updateContent(@Param("id") Long id,
                      @Param("orgId") Long orgId,
                      @Param("workspaceId") Long workspaceId,
                      @Param("content") String content,
                      @Param("severity") String severity,
                      @Param("mentionedUserIds") List<Long> mentionedUserIds);

    @Update("UPDATE review_comment " +
            "   SET resolved = #{resolved}, " +
            "       resolved_at = CASE WHEN #{resolved} THEN NOW() ELSE NULL END, " +
            "       resolved_by = CASE WHEN #{resolved} THEN #{userId} ELSE NULL END, " +
            "       updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND is_deleted = FALSE")
    int updateResolved(@Param("id") Long id,
                       @Param("orgId") Long orgId,
                       @Param("workspaceId") Long workspaceId,
                       @Param("resolved") boolean resolved,
                       @Param("userId") Long userId);

    /** 查 review 未 resolved 的 critical 批注数(verdict 返 unresolvedCritical 用)*/
    @Select("SELECT COUNT(*) FROM review_comment " +
            " WHERE review_id = #{reviewId} " +
            "   AND severity = 'critical' " +
            "   AND resolved = FALSE " +
            "   AND is_deleted = FALSE")
    int countUnresolvedCritical(@Param("reviewId") Long reviewId);

    @Select("SELECT COUNT(*) FROM review_comment " +
            " WHERE review_id = #{reviewId} AND is_deleted = FALSE")
    int countTotal(@Param("reviewId") Long reviewId);

    @Select("SELECT COUNT(*) FROM review_comment " +
            " WHERE review_id = #{reviewId} AND resolved = TRUE AND is_deleted = FALSE")
    int countResolved(@Param("reviewId") Long reviewId);

    @Update("UPDATE review_comment " +
            "   SET is_deleted = TRUE, " +
            "       updated_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND org_id = #{orgId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND is_deleted = FALSE")
    int softDelete(@Param("id") Long id,
                   @Param("orgId") Long orgId,
                   @Param("workspaceId") Long workspaceId);
}
