package com.reels.module.auth.entity;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class UserAccount {
    private Long id;
    private String userId;
    private String email;
    private String phone;
    private String passwordHash;
    private String displayName;
    private String avatarUrl;
    private String status;
    private Boolean isSuperAdmin;
    private OffsetDateTime lastLoginAt;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
