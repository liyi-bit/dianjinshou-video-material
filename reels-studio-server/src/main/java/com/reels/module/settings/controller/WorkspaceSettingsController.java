package com.reels.module.settings.controller;

import com.reels.common.Result;
import com.reels.common.tenant.RequirePermission;
import com.reels.module.settings.dto.RolePermissionMatrixDTO;
import com.reels.module.settings.dto.UpdateWorkspaceSettingsRequest;
import com.reels.module.settings.dto.WorkspaceSettingsDTO;
import com.reels.module.settings.service.WorkspaceSettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * M1-016 子页 1 · 工作区设置。
 *
 * GET 要 system:settings(只读),PUT 要 workspace:manage(元数据写入)。
 * org_admin + ws_admin 全通过,其他角色 403001。
 */
@RestController
@RequestMapping("/api/v1/settings")
@RequiredArgsConstructor
public class WorkspaceSettingsController {

    private final WorkspaceSettingsService service;

    @GetMapping("/workspace")
    @RequirePermission("system:settings")
    public Result<WorkspaceSettingsDTO> get() {
        return Result.ok(service.getCurrent());
    }

    @PutMapping("/workspace")
    @RequirePermission("workspace:manage")
    public Result<WorkspaceSettingsDTO> update(@Valid @RequestBody UpdateWorkspaceSettingsRequest req) {
        return Result.ok(service.update(req));
    }

    @GetMapping("/role-permissions")
    @RequirePermission("system:settings")
    public Result<RolePermissionMatrixDTO> getRolePermissions() {
        return Result.ok(service.getRolePermissionMatrix());
    }
}
