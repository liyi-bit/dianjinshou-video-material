package com.reels.module.auth.mapper;

import com.reels.module.auth.entity.UserWorkspaceView;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface UserWorkspaceMapper {

    /**
     * 某用户可访问的所有工作区(联表 workspace + organization + user_workspace_role
     * + 子查询 memberCount/assetCount)。M1-015 起返回 v3.5 终版 A1 全字段。
     */
    @Select("""
            SELECT w.id           AS workspaceId,
                   w.workspace_id AS workspaceCode,
                   w.name         AS workspaceName,
                   w.description  AS workspaceDescription,
                   w.type         AS workspaceType,
                   o.id           AS orgId,
                   o.org_id       AS orgCode,
                   o.name         AS orgName,
                   uwr.role       AS role,
                   uwr.last_accessed_at AS lastAccessedAt,
                   (SELECT COUNT(DISTINCT user_id)
                      FROM user_workspace_role
                     WHERE workspace_id = w.id) AS memberCount,
                   (SELECT COUNT(*)
                      FROM asset
                     WHERE workspace_id = w.id
                       AND is_deleted = FALSE) AS assetCount
              FROM user_workspace_role uwr
              JOIN workspace    w ON w.id = uwr.workspace_id
              JOIN organization o ON o.id = uwr.org_id
             WHERE uwr.user_id    = #{userId}
               AND w.is_deleted  = FALSE
             ORDER BY uwr.last_accessed_at DESC NULLS LAST, w.id
            """)
    List<UserWorkspaceView> listWorkspacesOfUser(@Param("userId") Long userId);

    /**
     * 某用户在某工作区的 membership(用于 switch-workspace 鉴权)+ 完整聚合字段。
     */
    @Select("""
            SELECT w.id           AS workspaceId,
                   w.workspace_id AS workspaceCode,
                   w.name         AS workspaceName,
                   w.description  AS workspaceDescription,
                   w.type         AS workspaceType,
                   o.id           AS orgId,
                   o.org_id       AS orgCode,
                   o.name         AS orgName,
                   uwr.role       AS role,
                   uwr.last_accessed_at AS lastAccessedAt,
                   (SELECT COUNT(DISTINCT user_id)
                      FROM user_workspace_role
                     WHERE workspace_id = w.id) AS memberCount,
                   (SELECT COUNT(*)
                      FROM asset
                     WHERE workspace_id = w.id
                       AND is_deleted = FALSE) AS assetCount
              FROM user_workspace_role uwr
              JOIN workspace    w ON w.id = uwr.workspace_id
              JOIN organization o ON o.id = uwr.org_id
             WHERE uwr.user_id   = #{userId}
               AND w.id         = #{workspaceId}
               AND w.is_deleted = FALSE
             LIMIT 1
            """)
    UserWorkspaceView findMembership(@Param("userId") Long userId,
                                     @Param("workspaceId") Long workspaceId);

    /**
     * 超级管理员切换到任意工作区时使用:不校验 membership,直接按 workspace.id 查完整聚合信息。
     * role 固定返回 'org_admin'(超管在任何工作区内享有最高权限)。
     */
    @Select("""
            SELECT w.id           AS workspaceId,
                   w.workspace_id AS workspaceCode,
                   w.name         AS workspaceName,
                   w.description  AS workspaceDescription,
                   w.type         AS workspaceType,
                   o.id           AS orgId,
                   o.org_id       AS orgCode,
                   o.name         AS orgName,
                   'org_admin'    AS role,
                   NULL           AS lastAccessedAt,
                   (SELECT COUNT(DISTINCT user_id)
                      FROM user_workspace_role
                     WHERE workspace_id = w.id) AS memberCount,
                   (SELECT COUNT(*)
                      FROM asset
                     WHERE workspace_id = w.id
                       AND is_deleted = FALSE) AS assetCount
              FROM workspace w
              JOIN organization o ON o.id = w.org_id
             WHERE w.id         = #{workspaceId}
               AND w.is_deleted = FALSE
             LIMIT 1
            """)
    UserWorkspaceView findWorkspaceByIdIgnoreMembership(@Param("workspaceId") Long workspaceId);

    /**
     * switch-workspace 时打卡 last_accessed_at(UX-05 最近访问)。
     */
    @Update("""
            UPDATE user_workspace_role
               SET last_accessed_at = NOW()
             WHERE user_id      = #{userId}
               AND workspace_id = #{workspaceId}
            """)
    int touchLastAccessed(@Param("userId") Long userId,
                          @Param("workspaceId") Long workspaceId);
}
