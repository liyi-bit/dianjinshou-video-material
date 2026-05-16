package com.reels.module.auth.dto;

import com.reels.module.auth.entity.UserAccount;
import lombok.Data;

@Data
public class UserDTO {
    private Long id;
    private String userId;
    private String email;
    private String displayName;
    private String avatarUrl;
    private Boolean isSuperAdmin;

    public static UserDTO from(UserAccount u) {
        UserDTO d = new UserDTO();
        d.id = u.getId();
        d.userId = u.getUserId();
        d.email = u.getEmail();
        d.displayName = u.getDisplayName();
        d.avatarUrl = u.getAvatarUrl();
        d.isSuperAdmin = u.getIsSuperAdmin();
        return d;
    }
}
