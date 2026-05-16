package com.reels.module.auth.mapper;

import com.reels.module.auth.entity.UserAccount;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface UserAccountMapper {

    @Select("""
            SELECT id, user_id, email, phone, password_hash, display_name,
                   avatar_url, status, is_super_admin, last_login_at,
                   created_at, updated_at
              FROM user_account
             WHERE email = #{email}
             LIMIT 1
            """)
    UserAccount findByEmail(@Param("email") String email);

    @Select("""
            SELECT id, user_id, email, phone, password_hash, display_name,
                   avatar_url, status, is_super_admin, last_login_at,
                   created_at, updated_at
              FROM user_account
             WHERE id = #{id}
             LIMIT 1
            """)
    UserAccount findById(@Param("id") Long id);

    @Update("UPDATE user_account SET last_login_at = NOW() WHERE id = #{id}")
    int touchLastLogin(@Param("id") Long id);

    /** V27 · 管理员新建成员 */
    @Insert("""
            INSERT INTO user_account
              (user_id, email, password_hash, display_name, status, is_super_admin, created_at, updated_at)
            VALUES
              (#{userId}, #{email}, #{passwordHash}, #{displayName}, 'active', false, NOW(), NOW())
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(UserAccount account);

    /** V27 · 管理员重置成员密码 */
    @Update("UPDATE user_account SET password_hash = #{passwordHash}, updated_at = NOW() WHERE id = #{id}")
    int updatePasswordHash(@Param("id") Long id, @Param("passwordHash") String passwordHash);

    /** V42 · 用户自助更换邮箱(已在 service 层校验新邮箱未占用) */
    @Update("UPDATE user_account SET email = #{email}, updated_at = NOW() WHERE id = #{id}")
    int updateEmail(@Param("id") Long id, @Param("email") String email);
}
