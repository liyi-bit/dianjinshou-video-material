package com.reels.module.asset.controller;

import com.reels.common.PageResult;
import com.reels.common.Result;
import com.reels.module.asset.dto.AssetDetailDTO;
import com.reels.module.asset.dto.AssetListItemDTO;
import com.reels.module.asset.dto.AssetListQuery;
import com.reels.module.asset.dto.BatchOpResultDTO;
import com.reels.module.asset.dto.FilterCountsDTO;
import com.reels.module.asset.dto.UpdateAssetRequest;
import com.reels.module.asset.service.AssetCommandService;
import com.reels.module.asset.service.AssetQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/assets")
@RequiredArgsConstructor
public class AssetController {

    private final AssetQueryService assetQueryService;
    private final AssetCommandService assetCommandService;

    @GetMapping
    public Result<PageResult<AssetListItemDTO>> list(@ModelAttribute AssetListQuery query) {
        return Result.ok(assetQueryService.list(query));
    }

    /** 快捷筛选各项计数,供侧栏 QuickFilters 显示角标 */
    @GetMapping("/filter-counts")
    public Result<FilterCountsDTO> filterCounts(@org.springframework.web.bind.annotation.RequestParam Long libraryId) {
        return Result.ok(assetQueryService.filterCounts(libraryId));
    }

    @GetMapping("/{id}")
    public Result<AssetDetailDTO> detail(@PathVariable Long id) {
        return Result.ok(assetQueryService.getDetail(id));
    }

    /** 替换素材标签(覆盖写) */
    @PostMapping("/{id}/tags")
    public Result<List<String>> updateTags(@PathVariable Long id, @RequestBody Map<String, List<String>> body) {
        List<String> tags = body.getOrDefault("tags", List.of());
        return Result.ok(assetCommandService.updateTags(id, tags));
    }

    /** 批量追加标签 */
    @PostMapping("/batch-tag")
    public Result<Integer> batchTag(@RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        List<Number> ids = (List<Number>) body.getOrDefault("assetIds", List.of());
        @SuppressWarnings("unchecked")
        List<String> tags = (List<String>) body.getOrDefault("tags", List.of());
        List<Long> assetIds = ids.stream().map(Number::longValue).toList();
        return Result.ok(assetCommandService.batchAddTags(assetIds, tags));
    }

    /** 更新素材元数据(title / notes 白名单) */
    @PatchMapping("/{id}")
    public Result<AssetDetailDTO> update(@PathVariable Long id,
                                         @RequestBody @Valid UpdateAssetRequest req) {
        return Result.ok(assetCommandService.updateMeta(id, req));
    }

    /**
     * V29 · 快捷筛选四状态互斥 —— 切换单条素材的 review_status。
     * body: {"status": "untagged" | "not_analyzed" | "analyzed" | "highlight"}
     */
    @PatchMapping("/{id}/review-status")
    public Result<AssetDetailDTO> updateReviewStatus(@PathVariable Long id,
                                                     @RequestBody Map<String, String> body) {
        String status = body.get("status");
        return Result.ok(assetCommandService.updateReviewStatus(id, status));
    }

    /**
     * 下载次数上报 · 前端 downloadManager fetch 成功后调用,原子 +1。
     * 跨租户或素材已删除 → 404005(不暴露差异)。
     */
    @PostMapping("/{id}/download-count")
    public Result<Void> reportDownload(@PathVariable Long id) {
        assetCommandService.incrementDownloadCount(id);
        return Result.ok();
    }

    /** V29 · 批量切换 review_status */
    @PostMapping("/batch-review-status")
    public Result<Integer> batchUpdateReviewStatus(@RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        List<Number> raw = (List<Number>) body.getOrDefault("assetIds", List.of());
        List<Long> ids = raw.stream().map(Number::longValue).toList();
        String status = (String) body.get("status");
        return Result.ok(assetCommandService.batchUpdateReviewStatus(ids, status));
    }

    /** 软删单条(移至回收站) */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        assetCommandService.softDelete(id);
        return Result.ok();
    }

    /** 批量软删(移至回收站) */
    @PostMapping("/batch-delete")
    public Result<BatchOpResultDTO> batchDelete(@RequestBody Map<String, List<Number>> body) {
        List<Number> raw = body.getOrDefault("assetIds", List.of());
        List<Long> ids = raw.stream().map(Number::longValue).toList();
        return Result.ok(assetCommandService.batchSoftDelete(ids));
    }

    /** 从回收站恢复单条 */
    @PostMapping("/{id}/restore")
    public Result<Void> restore(@PathVariable Long id) {
        assetCommandService.restore(id);
        return Result.ok();
    }

    /** 创建素材副本(同库同文件夹,共享底层文件,重置 AI / 拉片状态) */
    @PostMapping("/{id}/duplicate")
    public Result<AssetDetailDTO> duplicate(@PathVariable Long id) {
        return Result.ok(assetCommandService.duplicate(id));
    }

    /** 从回收站批量恢复 */
    @PostMapping("/batch-restore")
    public Result<BatchOpResultDTO> batchRestore(@RequestBody Map<String, List<Number>> body) {
        List<Number> raw = body.getOrDefault("assetIds", List.of());
        List<Long> ids = raw.stream().map(Number::longValue).toList();
        return Result.ok(assetCommandService.batchRestore(ids));
    }

    /** 永久删除单条(必须先在回收站) */
    @DeleteMapping("/{id}/permanent")
    public Result<Void> permanentDelete(@PathVariable Long id) {
        assetCommandService.permanentDelete(id);
        return Result.ok();
    }

    /** 批量永久删除(必须先在回收站;被成品引用的会被跳过) */
    @PostMapping("/batch-permanent-delete")
    public Result<BatchOpResultDTO> batchPermanentDelete(@RequestBody Map<String, List<Number>> body) {
        List<Number> raw = body.getOrDefault("assetIds", List.of());
        List<Long> ids = raw.stream().map(Number::longValue).toList();
        return Result.ok(assetCommandService.batchPermanentDelete(ids));
    }

    /**
     * 清空回收站 · 一键彻底清理。libraryId 为 null 时清理整个 workspace 的回收站;
     * 被成品引用的素材会被跳过,通过 BatchOpResultDTO.skipped 上报。
     */
    @PostMapping("/empty-trash")
    public Result<BatchOpResultDTO> emptyTrash(@RequestBody(required = false) Map<String, Number> body) {
        Long libraryId = null;
        if (body != null && body.get("libraryId") != null) {
            libraryId = body.get("libraryId").longValue();
        }
        return Result.ok(assetCommandService.emptyTrash(libraryId));
    }
}
