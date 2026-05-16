package com.reels.module.settings.dto;

import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class RolePermissionMatrixDTO {

    private List<String> roles;
    private List<PermissionItem> permissions;
    private Map<String, List<String>> matrix;

    @Data
    public static class PermissionItem {
        private String code;
        private String label;
        private String group;
    }
}
