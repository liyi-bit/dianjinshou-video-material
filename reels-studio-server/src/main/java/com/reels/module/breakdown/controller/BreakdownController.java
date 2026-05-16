package com.reels.module.breakdown.controller;

import com.reels.common.PageResult;
import com.reels.common.Result;
import com.reels.common.tenant.RequirePermission;
import com.reels.module.breakdown.dto.HotspotAnalyzeRequest;
import com.reels.module.breakdown.dto.HotspotAnalyzeResponse;
import com.reels.module.breakdown.dto.HotspotCommentRequest;
import com.reels.module.breakdown.dto.HotspotCommentVo;
import com.reels.module.breakdown.dto.HotspotTaskListItemVo;
import com.reels.module.breakdown.dto.HotspotTaskListQuery;
import com.reels.module.breakdown.dto.HotspotTaskVo;
import com.reels.module.breakdown.dto.HotspotUpsertRequest;
import com.reels.module.breakdown.dto.HotspotVo;
import com.reels.module.breakdown.service.BreakdownCommentService;
import com.reels.module.breakdown.service.BreakdownHotspotService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * P05 拉片工作台 · AI 爆点分析 + 爆点 CRUD + 评论。
 *
 * <p>权限沿用 {@code ai:use},org_admin / ws_admin / reviewer / creator 都持有。
 * 跨租户走 TenantSqlInterceptor 直接 404005。</p>
 */
@RestController
@RequestMapping("/api/v1/breakdown")
@RequiredArgsConstructor
public class BreakdownController {

    private final BreakdownHotspotService hotspotService;
    private final BreakdownCommentService commentService;

    // ─────────────────────────── 任务

    /**
     * POST /api/v1/breakdown/{assetId}/hotspot-analyze · 触发爆点分析,立即返回 taskId。
     * body 可空;若带 {startMs, endMs} 则只分析该区间。
     */
    @PostMapping("/{assetId}/hotspot-analyze")
    @RequirePermission("ai:use")
    public Result<HotspotAnalyzeResponse> startAnalyze(
            @PathVariable("assetId") Long assetId,
            @RequestBody(required = false) HotspotAnalyzeRequest req) {
        return Result.ok(hotspotService.startAnalyze(assetId, req));
    }

    /** GET /api/v1/breakdown/hotspot-tasks/{taskId} · 轮询任务进度。 */
    @GetMapping("/hotspot-tasks/{taskId}")
    @RequirePermission("ai:use")
    public Result<HotspotTaskVo> getTask(@PathVariable("taskId") String taskId) {
        return Result.ok(hotspotService.getTask(taskId));
    }

    /** V28 · GET /api/v1/breakdown/hotspot-tasks · 任务中心列表。 */
    @GetMapping("/hotspot-tasks")
    @RequirePermission("ai:use")
    public Result<PageResult<HotspotTaskListItemVo>> listTasks(@Valid @ModelAttribute HotspotTaskListQuery query) {
        return Result.ok(hotspotService.listTasks(query));
    }

    /**
     * DELETE /api/v1/breakdown/hotspot-tasks/completed · 一键清除已结束的爆款任务(completed / cancelled / failed)。
     * 注意:此端点必须在 /{taskId} 之前,否则 "completed" 会被当作 taskId 吃掉。
     */
    @DeleteMapping("/hotspot-tasks/completed")
    @RequirePermission("ai:use")
    public Result<Integer> clearFinishedTasks() {
        return Result.ok(hotspotService.clearFinishedTasks());
    }

    /** V28 · DELETE /api/v1/breakdown/hotspot-tasks/{taskId} · 删除任务记录(running 不允许)。 */
    @DeleteMapping("/hotspot-tasks/{taskId}")
    @RequirePermission("ai:use")
    public Result<Void> deleteTask(@PathVariable("taskId") String taskId) {
        hotspotService.deleteTask(taskId);
        return Result.ok(null);
    }

    /**
     * GET /api/v1/breakdown/{assetId}/hotspot-task/active · 状态恢复端点。
     * 返回某条素材最近一次任务(优先 running/pending,否则最近一次 completed/failed)。
     * 无任务时 data 为 null。
     */
    @GetMapping("/{assetId}/hotspot-task/active")
    @RequirePermission("ai:use")
    public Result<HotspotTaskVo> getActiveTask(@PathVariable("assetId") Long assetId) {
        return Result.ok(hotspotService.getActiveOrLatestTask(assetId));
    }

    // ─────────────────────────── 爆点

    /** GET /api/v1/breakdown/{assetId}/hotspots · 拉某条素材的爆点列表。 */
    @GetMapping("/{assetId}/hotspots")
    @RequirePermission("ai:use")
    public Result<List<HotspotVo>> listHotspots(@PathVariable("assetId") Long assetId) {
        return Result.ok(hotspotService.listHotspots(assetId));
    }

    /** POST /api/v1/breakdown/{assetId}/hotspots · 创建手动爆点(source='manual')。 */
    @PostMapping("/{assetId}/hotspots")
    @RequirePermission("ai:use")
    public Result<HotspotVo> createHotspot(
            @PathVariable("assetId") Long assetId,
            @RequestBody HotspotUpsertRequest req) {
        return Result.ok(hotspotService.createManual(assetId, req));
    }

    /** PATCH /api/v1/breakdown/hotspots/{hotspotId} · 编辑爆点(AI/manual 皆可)。 */
    @PatchMapping("/hotspots/{hotspotId}")
    @RequirePermission("ai:use")
    public Result<HotspotVo> updateHotspot(
            @PathVariable("hotspotId") String hotspotId,
            @RequestBody HotspotUpsertRequest req) {
        return Result.ok(hotspotService.update(hotspotId, req));
    }

    /** DELETE /api/v1/breakdown/hotspots/{hotspotId} · 删除爆点。 */
    @DeleteMapping("/hotspots/{hotspotId}")
    @RequirePermission("ai:use")
    public Result<Void> deleteHotspot(@PathVariable("hotspotId") String hotspotId) {
        hotspotService.delete(hotspotId);
        return Result.ok(null);
    }

    // ─────────────────────────── 评论

    /** GET /api/v1/breakdown/hotspots/{hotspotId}/comments · 评论列表(按 createdAt 升序)。 */
    @GetMapping("/hotspots/{hotspotId}/comments")
    @RequirePermission("ai:use")
    public Result<List<HotspotCommentVo>> listComments(@PathVariable("hotspotId") String hotspotId) {
        return Result.ok(commentService.list(hotspotId));
    }

    /** POST /api/v1/breakdown/hotspots/{hotspotId}/comments · 发布评论。 */
    @PostMapping("/hotspots/{hotspotId}/comments")
    @RequirePermission("ai:use")
    public Result<HotspotCommentVo> createComment(
            @PathVariable("hotspotId") String hotspotId,
            @Valid @RequestBody HotspotCommentRequest req) {
        return Result.ok(commentService.create(hotspotId, req));
    }

    /** PATCH /api/v1/breakdown/hotspot-comments/{commentId} · 编辑评论(仅作者)。 */
    @PatchMapping("/hotspot-comments/{commentId}")
    @RequirePermission("ai:use")
    public Result<HotspotCommentVo> updateComment(
            @PathVariable("commentId") String commentId,
            @Valid @RequestBody HotspotCommentRequest req) {
        return Result.ok(commentService.update(commentId, req));
    }

    /** DELETE /api/v1/breakdown/hotspot-comments/{commentId} · 删除评论(仅作者)。 */
    @DeleteMapping("/hotspot-comments/{commentId}")
    @RequirePermission("ai:use")
    public Result<Void> deleteComment(@PathVariable("commentId") String commentId) {
        commentService.delete(commentId);
        return Result.ok(null);
    }
}
