package com.reels.module.auth.dto;

import lombok.Data;

@Data
public class SwitchWorkspaceResponse {
    private String token;
    private WorkspaceDTO workspace;
}
