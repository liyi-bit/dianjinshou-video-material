package com.reels.common.tenant;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface RolePermissionMapper {

    @Select("SELECT permission FROM role_permission WHERE role = #{role}")
    List<String> listPermissionsByRole(@Param("role") String role);
}
