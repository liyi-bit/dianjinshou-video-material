package com.reels.module.breakdown.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.common.typehandler.LongListTypeHandler;
import com.reels.module.breakdown.dto.HotspotCommentVo;
import com.reels.module.breakdown.entity.BreakdownHotspotComment;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface BreakdownHotspotCommentMapper {

    @Insert("""
            INSERT INTO breakdown_hotspot_comment
                (comment_id, hotspot_id, asset_id, org_id, workspace_id,
                 parent_id, content, mentions, created_by)
            VALUES
                (#{commentId}, #{hotspotId}, #{assetId}, #{orgId}, #{workspaceId},
                 #{parentId}, #{content},
                 COALESCE(#{mentions,jdbcType=ARRAY,typeHandler=com.reels.common.typehandler.LongListTypeHandler}, ARRAY[]::BIGINT[]),
                 #{createdBy})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(BreakdownHotspotComment row);

    @TenantScoped(table = "c")
    @Select("""
            SELECT c.comment_id, c.hotspot_id, c.parent_id, c.content, c.mentions,
                   c.created_by, c.created_at, c.updated_at,
                   u.display_name AS created_by_name,
                   u.avatar_url   AS created_by_avatar
              FROM breakdown_hotspot_comment c
              LEFT JOIN user_account u ON u.id = c.created_by
             WHERE c.hotspot_id = #{hotspotId}
             ORDER BY c.created_at ASC
            """)
    @Results({
            @Result(column = "comment_id", property = "commentId"),
            @Result(column = "hotspot_id", property = "hotspotId"),
            @Result(column = "parent_id", property = "parentId"),
            @Result(column = "mentions", property = "mentions", typeHandler = LongListTypeHandler.class),
            @Result(column = "created_by", property = "createdBy"),
            @Result(column = "created_by_name", property = "createdByName"),
            @Result(column = "created_by_avatar", property = "createdByAvatar"),
            @Result(column = "created_at", property = "createdAt"),
            @Result(column = "updated_at", property = "updatedAt"),
    })
    List<HotspotCommentVo> listByHotspotId(@Param("hotspotId") String hotspotId);

    @TenantScoped(table = "breakdown_hotspot_comment")
    @Select("""
            SELECT id, comment_id, hotspot_id, asset_id, org_id, workspace_id,
                   parent_id, content, mentions, created_by, created_at, updated_at
              FROM breakdown_hotspot_comment
             WHERE comment_id = #{commentId}
             LIMIT 1
            """)
    @Results({
            @Result(column = "comment_id", property = "commentId"),
            @Result(column = "hotspot_id", property = "hotspotId"),
            @Result(column = "asset_id", property = "assetId"),
            @Result(column = "org_id", property = "orgId"),
            @Result(column = "workspace_id", property = "workspaceId"),
            @Result(column = "parent_id", property = "parentId"),
            @Result(column = "mentions", property = "mentions", typeHandler = LongListTypeHandler.class),
            @Result(column = "created_by", property = "createdBy"),
            @Result(column = "created_at", property = "createdAt"),
            @Result(column = "updated_at", property = "updatedAt"),
    })
    BreakdownHotspotComment findByCommentId(@Param("commentId") String commentId);

    @TenantScoped(table = "breakdown_hotspot_comment")
    @Update("""
            UPDATE breakdown_hotspot_comment
               SET content = #{content},
                   mentions = COALESCE(#{mentions,jdbcType=ARRAY,typeHandler=com.reels.common.typehandler.LongListTypeHandler}, mentions),
                   updated_at = NOW()
             WHERE comment_id = #{commentId}
            """)
    int updateContent(@Param("commentId") String commentId,
                      @Param("content") String content,
                      @Param("mentions") List<Long> mentions);

    @TenantScoped(table = "breakdown_hotspot_comment")
    @Delete("""
            DELETE FROM breakdown_hotspot_comment
             WHERE comment_id = #{commentId}
            """)
    int deleteByCommentId(@Param("commentId") String commentId);
}
