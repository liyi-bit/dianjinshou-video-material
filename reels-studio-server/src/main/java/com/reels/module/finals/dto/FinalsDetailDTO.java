package com.reels.module.finals.dto;

import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * GET /api/v1/finals/{id} 完整详情。
 */
@Data
public class FinalsDetailDTO {
    private Long id;
    private String finalId;
    private Long orgId;
    private Long workspaceId;

    private String title;
    private String description;

    private Long scriptId;
    private String scriptVersion;
    private String scriptTitle;

    private Long videoAssetId;
    private String videoUrl;         // presigned playback URL
    private String videoFormat;      // mp4/mov…

    private Long coverAssetId;
    private String coverUrl;         // presigned TTL 600s

    private Integer durationSeconds;

    private String status;
    private Long currentReviewId;
    private Integer latestReviewScore;   // 最新一条审核(current_review_id)的 score,1-5,可空
    private OffsetDateTime publishedAt;
    private Integer publishCount;

    private Map<String, Object> createdBy;  // { id, name }
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    private List<FinalsUsedAssetDTO> usedAssets;
}
