package com.reels.module.auth.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SwitchWorkspaceRequest {
    @NotNull
    private Long workspaceId;
}
