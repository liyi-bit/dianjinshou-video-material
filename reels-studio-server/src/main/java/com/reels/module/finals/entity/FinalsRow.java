package com.reels.module.finals.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * V16 finals 表行。
 * JOIN user_account 的 createdByName 在 service 层 map 时填充。
 */
@Data
public class FinalsRow {
    private Long id;
    private String finalId;          // FIN-YYYY-MM-XXXXX
    private Long orgId;
    private Long workspaceId;

    private String title;
    private String description;

    private Long scriptId;           // nullable
    private String scriptVersion;    // 冗余快照

    private Long videoAssetId;
    private Long coverAssetId;       // nullable
    private Integer durationSeconds; // 冗余 asset.duration

    private String status;           // draft/pending_review/approved/rejected/published/archived

    private Long currentReviewId;    // nullable
    private OffsetDateTime publishedAt;
    private Integer publishCount;

    private Boolean isDeleted;
    private Long createdBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    // JOIN 字段(listByQuery / findById 填充)
    private String createdByName;
    private String scriptTitle;      // JOIN script.title(nullable)
    private Integer latestReviewScore; // JOIN review.score · 通过 current_review_id 取最新评分 · nullable
}
