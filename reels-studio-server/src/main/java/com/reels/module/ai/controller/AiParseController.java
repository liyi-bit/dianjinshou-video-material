package com.reels.module.ai.controller;

import com.reels.common.PageResult;
import com.reels.common.Result;
import com.reels.common.tenant.RequirePermission;
import com.reels.module.ai.dto.AiParseBatchRequest;
import com.reels.module.ai.dto.AiParseBatchResponse;
import com.reels.module.ai.dto.AiParseSingleRequest;
import com.reels.module.ai.dto.AiParseSingleResponse;
import com.reels.module.ai.dto.AiParseTaskListItemDTO;
import com.reels.module.ai.dto.AiParseTaskListQuery;
import com.reels.module.ai.service.AiParseService;
import com.reels.module.ai.vision.VisionEngineDescriptor;
import java.util.List;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * M1-019 · 调整 4 · 用户手动触发 AI 深度解析。
 *
 * <p>权限:{@code ai:use}(org_admin/ws_admin/reviewer/creator 均持有,见 V2 种子数据)。
 * 注:M1-Adjustments.md 原文写 {@code asset:write},但 V2 权限字典无该 key,改用语义等价的
 * {@code ai:use}(「使用 AI 功能」)。
 * 跨租户走 TenantSqlInterceptor 过滤 → 404005。</p>
 */
@RestController
@RequestMapping("/api/v1/assets")
@RequiredArgsConstructor
public class AiParseController {

    private final AiParseService aiParseService;

    /**
     * POST /api/v1/assets/{id}/ai-parse · 单条手动触发 AI 解析。
     * body: {"level": "P1" | "P2"}(默认 P2)
     */
    @PostMapping("/{id}/ai-parse")
    @RequirePermission("ai:use")
    public Result<AiParseSingleResponse> triggerSingle(
            @PathVariable("id") Long assetId,
            @Valid @RequestBody(required = false) AiParseSingleRequest req) {
        String level = req == null ? null : req.getLevel();
        String engine = req == null ? null : req.getEngine();
        return Result.ok(aiParseService.triggerSingle(assetId, level, engine));
    }

    /**
     * POST /api/v1/assets/ai-parse/batch · 批量手动触发。
     * body: {"assetIds": [...], "level": "P1" | "P2", "engine": "..."}
     */
    @PostMapping("/ai-parse/batch")
    @RequirePermission("ai:use")
    public Result<AiParseBatchResponse> triggerBatch(@Valid @RequestBody AiParseBatchRequest req) {
        return Result.ok(aiParseService.triggerBatch(req.getAssetIds(), req.getLevel(), req.getEngine()));
    }

    /**
     * GET /api/v1/assets/ai-parse/engines · M2 · 可用视觉引擎清单。
     * 前端在触发 AI 解析前拉一次,展示下拉框供用户切换。
     */
    @GetMapping("/ai-parse/engines")
    @RequirePermission("ai:use")
    public Result<List<VisionEngineDescriptor>> listEngines() {
        return Result.ok(aiParseService.listEngines());
    }

    /**
     * GET /api/v1/assets/ai-parse/tasks · M2-Sprint3(F2 qa→be)· 任务队列查询。
     *
     * Query:
     *   status?   pending|running|completed|failed|cancelled · 逗号分隔多值 · "all" 全量 · 默认 pending+running+failed
     *   page?     默认 1
     *   pageSize? 默认 20 · 上限 50
     *
     * 租户隔离走 @TenantScoped(force=true) · 超管也只看当前 workspace。
     */
    @GetMapping("/ai-parse/tasks")
    @RequirePermission("ai:use")
    public Result<PageResult<AiParseTaskListItemDTO>> listTasks(@Valid @ModelAttribute AiParseTaskListQuery query) {
        return Result.ok(aiParseService.listTasks(query));
    }

    /**
     * DELETE /api/v1/assets/ai-parse/tasks/{taskId} · 删除未完成的解析任务。
     * pending/failed/completed/cancelled 可删,running 不可删。
     */
    @DeleteMapping("/ai-parse/tasks/{taskId}")
    @RequirePermission("ai:use")
    public Result<Void> deleteTask(@PathVariable("taskId") String taskId) {
        aiParseService.deleteTask(taskId);
        return Result.ok(null);
    }

    /**
     * POST /api/v1/assets/ai-parse/tasks/{taskId}/cancel · 取消正在进行的解析任务。
     * pending/running → cancelled,并尝试中断 Worker 线程。
     */
    @PostMapping("/ai-parse/tasks/{taskId}/cancel")
    @RequirePermission("ai:use")
    public Result<Void> cancelTask(@PathVariable("taskId") String taskId) {
        aiParseService.cancelTask(taskId);
        return Result.ok(null);
    }

    /**
     * DELETE /api/v1/assets/ai-parse/tasks/completed · 一键清除已结束的任务(completed / cancelled / failed)。
     */
    @DeleteMapping("/ai-parse/tasks/completed")
    @RequirePermission("ai:use")
    public Result<Integer> clearCompleted() {
        int count = aiParseService.clearCompleted();
        return Result.ok(count);
    }
}
