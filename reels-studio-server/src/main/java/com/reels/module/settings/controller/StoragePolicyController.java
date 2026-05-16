package com.reels.module.settings.controller;

import com.reels.common.Result;
import com.reels.common.tenant.RequirePermission;
import com.reels.module.settings.dto.CreateStoragePolicyRequest;
import com.reels.module.settings.dto.StoragePolicyDTO;
import com.reels.module.settings.dto.UpdateStoragePolicyRequest;
import com.reels.module.settings.service.StoragePolicyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * M1-016 子页 2 · 存储策略 CRUD。
 *
 * 统一走 system:settings 权限(Q2 b 决策)。所有端点对 org_admin + ws_admin 开放。
 */
@RestController
@RequestMapping("/api/v1/settings/storage-policies")
@RequiredArgsConstructor
public class StoragePolicyController {

    private final StoragePolicyService service;

    @GetMapping
    @RequirePermission("system:settings")
    public Result<List<StoragePolicyDTO>> list() {
        return Result.ok(service.list());
    }

    @PostMapping
    @RequirePermission("system:settings")
    public Result<StoragePolicyDTO> create(@Valid @RequestBody CreateStoragePolicyRequest req) {
        return Result.ok(service.create(req));
    }

    @PutMapping("/{id}")
    @RequirePermission("system:settings")
    public Result<StoragePolicyDTO> update(@PathVariable Long id,
                                           @Valid @RequestBody UpdateStoragePolicyRequest req) {
        return Result.ok(service.update(id, req));
    }

    @DeleteMapping("/{id}")
    @RequirePermission("system:settings")
    public Result<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return Result.ok();
    }
}
