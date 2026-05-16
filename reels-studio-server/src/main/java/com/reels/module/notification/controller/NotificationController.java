package com.reels.module.notification.controller;

import com.reels.common.PageResult;
import com.reels.common.Result;
import com.reels.module.notification.dto.MarkAllReadResult;
import com.reels.module.notification.dto.NotificationDTO;
import com.reels.module.notification.dto.NotificationQuery;
import com.reels.module.notification.dto.UnreadCountDTO;
import com.reels.module.notification.service.NotificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * M1-017 通知系统 · 用户侧 4 端点。
 *
 * 无 @RequirePermission(所有 4 端点)· 用户只能访问自己的通知,service 层 F5 守兜底。
 */
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService service;

    @GetMapping
    public Result<PageResult<NotificationDTO>> list(@Valid @ModelAttribute NotificationQuery query) {
        return Result.ok(service.list(query));
    }

    @GetMapping("/unread-count")
    public Result<UnreadCountDTO> unreadCount() {
        return Result.ok(service.unreadCount());
    }

    @PutMapping("/{id}/read")
    public Result<NotificationDTO> markRead(@PathVariable Long id) {
        return Result.ok(service.markRead(id));
    }

    @PutMapping("/read-all")
    public Result<MarkAllReadResult> markAllRead(@RequestParam(required = false) String type) {
        return Result.ok(service.markAllRead(type));
    }

    @DeleteMapping
    public Result<MarkAllReadResult> clearAll(@RequestParam(required = false) String type) {
        return Result.ok(service.clearAll(type));
    }
}
