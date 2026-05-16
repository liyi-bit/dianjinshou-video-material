package com.reels.module.finals.dto;

import lombok.Data;

import java.time.OffsetDateTime;
import java.util.Map;

/**
 * GET /api/v1/finals 列表项。
 */
@Data
public class FinalsListItemDTO {
    private Long id;
    private String finalId;          // FIN-YYYY-MM-XXXXX
    private String title;
    private String status;           // draft/pending_review/approved/rejected/published/archived
    private Long scriptId;
    private String scriptVersion;
    private Long videoAssetId;
    private String coverUrl;         // presigned TTL 600s
    private Integer durationSeconds;
    private Long currentReviewId;
    private Integer latestReviewScore;   // 最新一条审核(current_review_id)的 score,1-5,可空
    private Integer publishCount;
    private Map<String, Object> createdBy;  // { id, name }
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
