package com.reels.module.finals.controller;

import com.reels.common.PageResult;
import com.reels.common.Result;
import com.reels.common.tenant.RequirePermission;
import com.reels.module.finals.dto.CreateFinalsRequest;
import com.reels.module.finals.dto.FinalsDetailDTO;
import com.reels.module.finals.dto.FinalsListItemDTO;
import com.reels.module.finals.dto.FinalsListQuery;
import com.reels.module.finals.dto.FinalsUsedAssetDTO;
import com.reels.module.finals.dto.SubmitFinalReviewResponseDTO;
import com.reels.module.finals.dto.UpdateFinalsRequest;
import com.reels.module.finals.service.FinalsService;
import com.reels.module.script.dto.SubmitReviewRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * M2-011 成品管理 controller · 7 端点。
 *
 * 权限(V2 seed 零新增):
 *   - GET    列表 / 详情 / 素材引用  · final:upload(service 层 F5 scope filter)
 *   - POST   创建                   · final:upload
 *   - PUT    更新元数据             · final:upload(creator/editor 仅自己的 · service 层守)
 *   - DELETE 软删                   · final:upload(同上)
 *   - POST   submit-review          · review:submit
 */
@RestController
@RequestMapping("/api/v1/finals")
@RequiredArgsConstructor
public class FinalsController {

    private final FinalsService finalsService;

    @GetMapping
    @RequirePermission("final:upload")
    public Result<PageResult<FinalsListItemDTO>> list(@Valid @ModelAttribute FinalsListQuery query) {
        return Result.ok(finalsService.list(query));
    }

    @PostMapping
    @RequirePermission("final:upload")
    public Result<FinalsDetailDTO> create(@Valid @RequestBody CreateFinalsRequest req) {
        return Result.ok(finalsService.create(req));
    }

    @GetMapping("/{id}")
    @RequirePermission("final:upload")
    public Result<FinalsDetailDTO> detail(@PathVariable Long id) {
        return Result.ok(finalsService.getDetail(id));
    }

    @PutMapping("/{id}")
    @RequirePermission("final:upload")
    public Result<FinalsDetailDTO> update(@PathVariable Long id,
                                          @RequestBody Map<String, Object> rawBody) {
        // patch 语义:从原始 Map 中判断 coverAssetId 是否显式出现
        UpdateFinalsRequest req = new UpdateFinalsRequest();
        if (rawBody.containsKey("title") && rawBody.get("title") != null) {
            req.setTitle(rawBody.get("title").toString());
        }
        if (rawBody.containsKey("description")) {
            Object v = rawBody.get("description");
            req.setDescription(v != null ? v.toString() : null);
        }
        if (rawBody.containsKey("coverAssetId")) {
            req.setCoverAssetIdPresent(true);
            Object v = rawBody.get("coverAssetId");
            if (v != null) {
                req.setCoverAssetId(((Number) v).longValue());
            }
        }
        return Result.ok(finalsService.update(id, req));
    }

    @DeleteMapping("/{id}")
    @RequirePermission("final:upload")
    public Result<Void> delete(@PathVariable Long id) {
        finalsService.delete(id);
        return Result.ok(null);
    }

    @PostMapping("/{id}/submit-review")
    @RequirePermission("review:submit")
    public Result<SubmitFinalReviewResponseDTO> submitReview(@PathVariable Long id,
                                                             @RequestBody(required = false)
                                                             SubmitReviewRequest req) {
        return Result.ok(finalsService.submitReview(id, req));
    }

    @GetMapping("/{id}/assets")
    @RequirePermission("final:upload")
    public Result<List<FinalsUsedAssetDTO>> getAssets(@PathVariable Long id) {
        return Result.ok(finalsService.getAssets(id));
    }
}
