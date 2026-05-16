package com.reels.module.notification.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.module.notification.entity.NotificationRow;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * M1-017 通知 mapper · 7 方法。
 *
 * 所有 SELECT 走 @TenantScoped(workspaceScoped=false),只自动追加 org_id = ?;
 * workspace 范围(NULL OR = ?)由 SQL 手写,同 M1-016 storage_policy list 模式。
 *
 * UPDATE/INSERT 不被拦截器改写,手写 user_id 兜底防越权。
 */
@Mapper
public interface NotificationMapper {

    @TenantScoped(table = "notification", workspaceScoped = false)
    @Select("<script>" +
            "SELECT id, org_id, workspace_id, user_id, type, title, body, link, " +
            "       redirect_uri, payload::text AS payload_json, read_at, created_at " +
            "  FROM notification " +
            " WHERE user_id = #{userId} " +
            "   AND (workspace_id IS NULL OR workspace_id = #{workspaceId,jdbcType=BIGINT}) " +
            "   AND created_at >= #{since}" +
            "   <if test='type != null'>AND type = #{type}</if>" +
            "   <if test='unreadOnly != null and unreadOnly'>AND read_at IS NULL</if>" +
            " ORDER BY created_at DESC " +
            " LIMIT #{limit} OFFSET #{offset}" +
            "</script>")
    List<NotificationRow> listByQuery(@Param("userId") Long userId,
                                      @Param("workspaceId") Long workspaceId,
                                      @Param("type") String type,
                                      @Param("unreadOnly") Boolean unreadOnly,
                                      @Param("offset") int offset,
                                      @Param("limit") int limit,
                                      @Param("since") OffsetDateTime since);

    @TenantScoped(table = "notification", workspaceScoped = false)
    @Select("<script>" +
            "SELECT COUNT(*) FROM notification " +
            " WHERE user_id = #{userId} " +
            "   AND (workspace_id IS NULL OR workspace_id = #{workspaceId,jdbcType=BIGINT}) " +
            "   AND created_at >= #{since}" +
            "   <if test='type != null'>AND type = #{type}</if>" +
            "   <if test='unreadOnly != null and unreadOnly'>AND read_at IS NULL</if>" +
            "</script>")
    long countByQuery(@Param("userId") Long userId,
                      @Param("workspaceId") Long workspaceId,
                      @Param("type") String type,
                      @Param("unreadOnly") Boolean unreadOnly,
                      @Param("since") OffsetDateTime since);

    /** 按 type 分组未读计数 · 一条 SQL 返 ≤4 行 */
    @TenantScoped(table = "notification", workspaceScoped = false)
    @Select("SELECT type, COUNT(*) AS cnt " +
            "  FROM notification " +
            " WHERE user_id = #{userId} " +
            "   AND read_at IS NULL " +
            "   AND (workspace_id IS NULL OR workspace_id = #{workspaceId,jdbcType=BIGINT}) " +
            " GROUP BY type")
    List<Map<String, Object>> countUnreadByType(@Param("userId") Long userId,
                                                 @Param("workspaceId") Long workspaceId);

    /** findById · 不强制 workspace 过滤,F5 守留 service 层 */
    @TenantScoped(table = "notification", workspaceScoped = false)
    @Select("SELECT id, org_id, workspace_id, user_id, type, title, body, link, " +
            "       redirect_uri, payload::text AS payload_json, read_at, created_at " +
            "  FROM notification " +
            " WHERE id = #{id}")
    NotificationRow findById(@Param("id") Long id);

    /** 标记单条 · 幂等 WHERE read_at IS NULL,重复标记返 0 */
    @Update("UPDATE notification " +
            "   SET read_at = NOW() " +
            " WHERE id = #{id} " +
            "   AND user_id = #{userId} " +
            "   AND read_at IS NULL")
    int markRead(@Param("id") Long id, @Param("userId") Long userId);

    /** 批量标记 · 可选 type 过滤 · 幂等过滤已读行 */
    @Update("<script>" +
            "UPDATE notification " +
            "   SET read_at = NOW() " +
            " WHERE user_id = #{userId} " +
            "   AND read_at IS NULL " +
            "   AND (workspace_id IS NULL OR workspace_id = #{workspaceId,jdbcType=BIGINT}) " +
            "   <if test='type != null'>AND type = #{type}</if>" +
            "</script>")
    int markAllRead(@Param("userId") Long userId,
                    @Param("workspaceId") Long workspaceId,
                    @Param("type") String type);

    /** 批量删除 · 可选 type 过滤 · 返回删除行数 */
    @Delete("<script>" +
            "DELETE FROM notification " +
            " WHERE user_id = #{userId} " +
            "   AND (workspace_id IS NULL OR workspace_id = #{workspaceId,jdbcType=BIGINT}) " +
            "   <if test='type != null'>AND type = #{type}</if>" +
            "</script>")
    int deleteAll(@Param("userId") Long userId,
                  @Param("workspaceId") Long workspaceId,
                  @Param("type") String type);

    @Insert("INSERT INTO notification " +
            "  (org_id, workspace_id, user_id, type, title, body, link, redirect_uri, payload) " +
            "VALUES (#{orgId}, #{workspaceId,jdbcType=BIGINT}, #{userId}, #{type}, " +
            "        #{title}, #{body}, #{link,jdbcType=VARCHAR}, " +
            "        #{redirectUri,jdbcType=VARCHAR}, #{payloadJson}::jsonb)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(NotificationRow row);
}
