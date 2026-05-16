package com.reels.module.user.dto;

import lombok.Data;

/**
 * GET /api/v1/users/search 响应项(6 字段)。
 * alreadyMember 是 SQL 层 LEFT JOIN user_workspace_role(当前 ws)计算的 boolean,
 * fe 据此给"已加入"灰态 badge,避免重复添加。
 */
@Data
public class UserSearchItemDTO {
    private Long id;                // user_account.id
    private String userCode;        // "USR-XXXXX"
    private String displayName;
    private String email;
    private String avatarUrl;
    private Boolean alreadyMember;
}
