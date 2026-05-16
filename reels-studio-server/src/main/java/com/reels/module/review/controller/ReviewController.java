package com.reels.module.review.controller;

import com.reels.common.PageResult;
import com.reels.common.Result;
import com.reels.common.tenant.RequirePermission;
import com.reels.module.review.dto.AddCommentRequest;
import com.reels.module.review.dto.EditCommentRequest;
import com.reels.module.review.dto.NeighborDTO;
import com.reels.module.review.dto.ResolveRequest;
import com.reels.module.review.dto.ReviewCommentDTO;
import com.reels.module.review.dto.ReviewDetailDTO;
import com.reels.module.review.dto.ReviewListItemDTO;
import com.reels.module.review.dto.ReviewListQuery;
import com.reels.module.review.dto.StartReviewResponseDTO;
import com.reels.module.review.dto.VerdictRequest;
import com.reels.module.review.dto.VerdictResponseDTO;
import com.reels.module.review.service.ReviewService;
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

import java.util.Map;

/**
 * M2-007 审核 controller · 9 REST 端点(+1 WS 独立 handler)。
 *
 * 权限矩阵:
 *   - 读取类(list / detail / neighbors)不设 @RequirePermission · 登录即可调,
 *     service 层按角色做 F5 scope filter(creator 只看自己 · reviewer 只看自己被派的)
 *   - 写入类(start / comments / verdict)不设静态注解,
 *     service 层按 review.target_type 动态分发 review:script vs review:video。
 */
@RestController
@RequestMapping("/api/v1/reviews")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;

    @GetMapping
    public Result<PageResult<ReviewListItemDTO>> list(@Valid @ModelAttribute ReviewListQuery query) {
        return Result.ok(reviewService.list(query));
    }

    @GetMapping("/{id}")
    public Result<ReviewDetailDTO> getDetail(@PathVariable Long id) {
        return Result.ok(reviewService.getDetail(id));
    }

    @GetMapping("/{id}/neighbors")
    public Result<NeighborDTO> getNeighbors(@PathVariable Long id) {
        return Result.ok(reviewService.getNeighbors(id));
    }

    @PostMapping("/{id}/start")
    public Result<StartReviewResponseDTO> start(@PathVariable Long id) {
        return Result.ok(reviewService.start(id));
    }

    @PostMapping("/{id}/comments")
    public Result<ReviewCommentDTO> addComment(@PathVariable Long id,
                                               @Valid @RequestBody AddCommentRequest req) {
        return Result.ok(reviewService.addComment(id, req));
    }

    @PutMapping("/comments/{id}")
    public Result<ReviewCommentDTO> editComment(@PathVariable Long id,
                                                @Valid @RequestBody EditCommentRequest req) {
        return Result.ok(reviewService.editComment(id, req));
    }

    @PutMapping("/comments/{id}/resolve")
    public Result<Map<String, Object>> resolveComment(@PathVariable Long id,
                                                      @Valid @RequestBody ResolveRequest req) {
        return Result.ok(reviewService.resolveComment(id, req.getResolved()));
    }

    @DeleteMapping("/comments/{id}")
    public Result<Void> deleteComment(@PathVariable Long id) {
        reviewService.deleteComment(id);
        return Result.ok(null);
    }

    @PostMapping("/{id}/verdict")
    public Result<VerdictResponseDTO> submitVerdict(@PathVariable Long id,
                                                    @Valid @RequestBody VerdictRequest req) {
        return Result.ok(reviewService.submitVerdict(id, req));
    }
}
