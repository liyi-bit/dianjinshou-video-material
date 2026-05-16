package com.reels.module.user.controller;

import com.reels.common.Result;
import com.reels.common.tenant.RequirePermission;
import com.reels.module.user.dto.UserSearchItemDTO;
import com.reels.module.user.service.UserSearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * M1-015 Q6 a · 当前 org 内的用户搜索(POST 团队成员的前置端点)。
 *
 * 权限挂 member:manage,防 creator/viewer 枚举用户库。
 * 未来 M2/M3 的 @mention / 分派 / 审核分配会复用这个端点。
 */
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserSearchController {

    private final UserSearchService service;

    @GetMapping("/search")
    @RequirePermission("member:manage")
    public Result<List<UserSearchItemDTO>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer limit) {
        return Result.ok(service.search(keyword, limit));
    }
}
