package com.reels.module.dashboard.controller;

import com.reels.common.Result;
import com.reels.common.tenant.RequirePermission;
import com.reels.module.dashboard.dto.KpiDTO;
import com.reels.module.dashboard.dto.KpiQuery;
import com.reels.module.dashboard.dto.TodoItemDTO;
import com.reels.module.dashboard.dto.TrendDTO;
import com.reels.module.dashboard.dto.TrendQuery;
import com.reels.module.dashboard.service.DashboardService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * M1-018 仪表盘 controller · 3 端点。
 *
 * 全挂 @RequirePermission("analytics:view")(V2 seed 已挂给 org_admin/ws_admin/
 * reviewer/creator · editor/operator 天然被拦截 403001)。
 *
 * scope=org 额外门槛在 service 层:需 org_admin/ws_admin/super_admin。
 */
@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService service;

    @GetMapping("/kpi")
    @RequirePermission("analytics:view")
    public Result<KpiDTO> kpi(@Valid @ModelAttribute KpiQuery query) {
        return Result.ok(service.kpi(query));
    }

    @GetMapping("/trend")
    @RequirePermission("analytics:view")
    public Result<TrendDTO> trend(@Valid @ModelAttribute TrendQuery query) {
        return Result.ok(service.trend(query));
    }

    @GetMapping("/todos")
    @RequirePermission("analytics:view")
    public Result<List<TodoItemDTO>> todos(@RequestParam(required = false) Integer limit) {
        return Result.ok(service.todos(limit));
    }
}
