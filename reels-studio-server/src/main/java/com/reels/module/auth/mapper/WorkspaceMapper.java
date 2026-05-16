package com.reels.module.auth.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import com.reels.module.auth.entity.WorkspaceRow;

@Mapper
public interface WorkspaceMapper {

    @Insert("INSERT INTO workspace (workspace_id, org_id, name, description, type, created_by) " +
            "VALUES (#{workspaceCode}, #{orgId}, #{name}, #{description,jdbcType=VARCHAR}, #{type}, #{createdBy})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(WorkspaceRow row);

    /** 在 user_workspace_role 中插入创建者为 org_admin 的成员记录 */
    @Insert("INSERT INTO user_workspace_role (user_id, workspace_id, org_id, role) " +
            "VALUES (#{userId}, #{workspaceId}, #{orgId}, 'org_admin')")
    int insertMembership(@Param("userId") Long userId,
                         @Param("workspaceId") Long workspaceId,
                         @Param("orgId") Long orgId);

    /** 同 org 下同名且未软删除的工作区数量，用于重名检查 */
    @Select("SELECT COUNT(*) FROM workspace WHERE org_id = #{orgId} AND name = #{name} AND is_deleted = FALSE")
    long countByOrgAndName(@Param("orgId") Long orgId, @Param("name") String name);

    /** org 下未软删除的工作区总数，用于防止删除最后一个 */
    @Select("SELECT COUNT(*) FROM workspace WHERE org_id = #{orgId} AND is_deleted = FALSE")
    long countActiveByOrg(@Param("orgId") Long orgId);

    @Update("UPDATE workspace SET is_deleted = TRUE, updated_at = NOW() " +
            "WHERE id = #{id} AND org_id = #{orgId} AND is_deleted = FALSE")
    int softDelete(@Param("id") Long id, @Param("orgId") Long orgId);
}
