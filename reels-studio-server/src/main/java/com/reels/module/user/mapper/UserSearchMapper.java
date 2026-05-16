package com.reels.module.user.mapper;

import com.reels.module.user.dto.UserSearchItemDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * M1-015 Q6 a · 用户搜索 mapper。
 *
 * 不走 @TenantScoped · user_account 表无 org_id 列,JSqlParser 追加会 column not exist。
 * org / workspace 过滤在 SQL 里手写:
 *   - INNER JOIN uwr_any ... org_id = ?       限定到当前 org 成员(F5 守)
 *   - LEFT JOIN uwr_ws ... workspace_id = ?   算 alreadyMember boolean
 *   - DISTINCT ua.id                         防同一 user 跨多 workspace 重复
 */
@Mapper
public interface UserSearchMapper {

    @Select("SELECT DISTINCT ua.id, ua.user_id AS user_code, ua.display_name, " +
            "       ua.email, ua.avatar_url, " +
            "       (uwr_ws.id IS NOT NULL) AS already_member " +
            "  FROM user_account ua " +
            "  INNER JOIN user_workspace_role uwr_any " +
            "       ON uwr_any.user_id = ua.id AND uwr_any.org_id = #{orgId} " +
            "  LEFT JOIN user_workspace_role uwr_ws " +
            "       ON uwr_ws.user_id = ua.id AND uwr_ws.workspace_id = #{workspaceId} " +
            " WHERE ua.status = 'active' " +
            "   AND (ua.display_name ILIKE CONCAT('%', #{keyword}, '%') " +
            "     OR ua.email ILIKE CONCAT('%', #{keyword}, '%') " +
            "     OR ua.user_id ILIKE CONCAT('%', #{keyword}, '%')) " +
            " ORDER BY already_member ASC, ua.display_name ASC " +
            " LIMIT #{limit}")
    List<UserSearchItemDTO> searchByKeyword(@Param("orgId") Long orgId,
                                            @Param("workspaceId") Long workspaceId,
                                            @Param("keyword") String keyword,
                                            @Param("limit") int limit);
}
