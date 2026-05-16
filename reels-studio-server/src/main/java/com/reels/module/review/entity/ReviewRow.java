package com.reels.module.review.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * V15 review 表行 · M2-007。
 * polymorphic target(script|final) + 冗余租户列 + 冗余 resolved/total comments 汇总。
 */
@Data
public class ReviewRow {
    private Long id;
    private String reviewId;          // REV-YYYY-MM-XXXXX
    private Long orgId;
    private Long workspaceId;

    private String targetType;        // script | final
    private Long targetId;
    private String targetVersion;

    private Long submitterId;
    private Long reviewerId;          // nullable
    private String urgency;           // low | normal | high
    private String note;

    private String status;            // pending | in_review | approved | conditional | rejected

    private String verdict;           // approved | conditional | rejected | null
    private String summary;
    private Integer score;            // 1-5 审核评分 · V29 · 仅成片必填,脚本可空
    private Integer resolvedComments;
    private Integer totalComments;

    private Boolean isDeleted;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private OffsetDateTime resolvedAt;

    // JOIN 字段(listByQuery / findById 填充)
    private String submitterName;
    private String reviewerName;
    private String targetTitle;
}
