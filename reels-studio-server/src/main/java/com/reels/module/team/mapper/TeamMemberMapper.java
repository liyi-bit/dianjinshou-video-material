package com.reels.module.team.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.module.team.entity.TeamMemberRow;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * M1-015 团队成员 mapper。
 *
 * SELECT 走 @TenantScoped(table="uwr") 别名,拦截器自动追加
 *   uwr.org_id = ? AND uwr.workspace_id = ?。
 * UPDATE/DELETE/INSERT 不被拦截器改写,手写 WHERE + 参数兜底。
 *
 * 首次使用表别名传给 @TenantScoped(M1-016 用真表名),实装后 DEBUG 日志需确认改写正确。
 */
@Mapper
public interface TeamMemberMapper {

    @TenantScoped(table = "uwr", force = true)
    @Select("<script>" +
            "SELECT uwr.id, uwr.user_id, uwr.workspace_id, uwr.org_id, uwr.role, " +
            "       uwr.joined_at, uwr.last_accessed_at, uwr.invited_by, uwr.notes, " +
            "       ua.user_id AS user_code, ua.display_name, ua.email, " +
            "       ua.avatar_url, ua.status " +
            "  FROM user_workspace_role uwr " +
            "  INNER JOIN user_account ua ON ua.id = uwr.user_id " +
            " <where> " +
            "   <if test='keyword != null and keyword != \"\"'>" +
            "     AND (ua.display_name ILIKE CONCAT('%', #{keyword}, '%') " +
            "       OR ua.email ILIKE CONCAT('%', #{keyword}, '%')) " +
            "   </if>" +
            "   <if test='role != null and role != \"\"'>" +
            "     AND uwr.role = #{role} " +
            "   </if>" +
            " </where> " +
            " ORDER BY CASE uwr.role " +
            "   WHEN 'org_admin' THEN 1 " +
            "   WHEN 'ws_admin'  THEN 2 " +
            "   WHEN 'reviewer'  THEN 3 " +
            "   WHEN 'creator'   THEN 4 " +
            "   WHEN 'editor'    THEN 5 " +
            "   WHEN 'operator'  THEN 6 " +
            "   ELSE 99 " +
            " END, uwr.joined_at ASC " +
            " LIMIT #{limit} OFFSET #{offset}" +
            "</script>")
    List<TeamMemberRow> listByQuery(@Param("keyword") String keyword,
                                    @Param("role") String role,
                                    @Param("offset") int offset,
                                    @Param("limit") int limit);

    @TenantScoped(table = "uwr", force = true)
    @Select("<script>" +
            "SELECT COUNT(*) FROM user_workspace_role uwr " +
            "  INNER JOIN user_account ua ON ua.id = uwr.user_id " +
            " <where> " +
            "   <if test='keyword != null and keyword != \"\"'>" +
            "     AND (ua.display_name ILIKE CONCAT('%', #{keyword}, '%') " +
            "       OR ua.email ILIKE CONCAT('%', #{keyword}, '%')) " +
            "   </if>" +
            "   <if test='role != null and role != \"\"'>" +
            "     AND uwr.role = #{role} " +
            "   </if>" +
            " </where>" +
            "</script>")
    long countByQuery(@Param("keyword") String keyword,
                      @Param("role") String role);

    @TenantScoped(table = "uwr", force = true)
    @Select("SELECT uwr.id, uwr.user_id, uwr.workspace_id, uwr.org_id, uwr.role, " +
            "       uwr.joined_at, uwr.last_accessed_at, uwr.invited_by, uwr.notes, " +
            "       ua.user_id AS user_code, ua.display_name, ua.email, " +
            "       ua.avatar_url, ua.status " +
            "  FROM user_workspace_role uwr " +
            "  INNER JOIN user_account ua ON ua.id = uwr.user_id " +
            " WHERE uwr.user_id = #{userId}")
    TeamMemberRow findByUserAndWorkspace(@Param("userId") Long userId);

    /** 不走 @TenantScoped · 跨 workspace 判断 target 是否属于当前 org */
    @Select("SELECT 1 FROM user_workspace_role " +
            " WHERE user_id = #{userId} AND org_id = #{orgId} " +
            " LIMIT 1")
    Integer existsInOrg(@Param("userId") Long userId, @Param("orgId") Long orgId);

    /** Q5 孤儿守 · 当前 workspace 的 org_admin 数量 */
    @TenantScoped(table = "user_workspace_role", force = true)
    @Select("SELECT COUNT(*) FROM user_workspace_role " +
            " WHERE role = 'org_admin'")
    long countOrgAdmins();

    @Insert("INSERT INTO user_workspace_role " +
            "  (user_id, workspace_id, org_id, role, invited_by, joined_at, notes) " +
            "VALUES (#{userId}, #{workspaceId}, #{orgId}, #{role}, " +
            "        #{invitedBy,jdbcType=BIGINT}, NOW(), #{notes,jdbcType=VARCHAR})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(TeamMemberRow row);

    @Update("UPDATE user_workspace_role " +
            "   SET notes = #{notes,jdbcType=VARCHAR} " +
            " WHERE user_id = #{userId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND org_id = #{orgId}")
    int updateNotes(@Param("userId") Long userId,
                    @Param("workspaceId") Long workspaceId,
                    @Param("orgId") Long orgId,
                    @Param("notes") String notes);

    @Update("UPDATE user_workspace_role " +
            "   SET role = #{role} " +
            " WHERE user_id = #{userId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND org_id = #{orgId}")
    int updateRole(@Param("userId") Long userId,
                   @Param("workspaceId") Long workspaceId,
                   @Param("orgId") Long orgId,
                   @Param("role") String role);

    @Delete("DELETE FROM user_workspace_role " +
            " WHERE user_id = #{userId} " +
            "   AND workspace_id = #{workspaceId} " +
            "   AND org_id = #{orgId}")
    int delete(@Param("userId") Long userId,
               @Param("workspaceId") Long workspaceId,
               @Param("orgId") Long orgId);
}
