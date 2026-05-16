package com.reels.module.auth.controller;

import com.reels.common.Result;
import com.reels.module.auth.dto.CreateWorkspaceRequest;
import com.reels.module.auth.dto.WorkspaceDTO;
import com.reels.module.auth.service.AuthService;
import com.reels.module.auth.service.WorkspaceService;
import com.reels.common.tenant.RequirePermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/workspaces")
@RequiredArgsConstructor
public class WorkspaceController {

    private final AuthService authService;
    private final WorkspaceService workspaceService;

    @GetMapping
    public Result<List<WorkspaceDTO>> listMyWorkspaces() {
        return Result.ok(authService.listMyWorkspaces());
    }

    /** 创建工作区。无需工作区上下文，workspace-select 页直接调用。 */
    @PostMapping
    public Result<WorkspaceDTO> create(@Valid @RequestBody CreateWorkspaceRequest req) {
        return Result.ok(workspaceService.create(req));
    }

    /** 删除工作区（软删除）。需要 workspace:create 权限（仅 org_admin）。 */
    @DeleteMapping("/{workspaceId}")
    @RequirePermission("workspace:create")
    public Result<Void> delete(@PathVariable Long workspaceId) {
        workspaceService.delete(workspaceId);
        return Result.ok(null);
    }
}
