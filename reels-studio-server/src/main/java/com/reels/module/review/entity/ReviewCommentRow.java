package com.reels.module.review.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * V15 review_comment 表行 · M2-007。
 * mentioned_user_ids 走 PG BIGINT[] · MyBatis 用自定义 TypeHandler 把 Long[] ↔ Array。
 */
@Data
public class ReviewCommentRow {
    private Long id;
    private Long reviewId;          // review.id(内部主键)
    private Long orgId;
    private Long workspaceId;

    private Long parentCommentId;   // nullable

    private Integer shotIndex;      // 脚本审核定位 · nullable
    private BigDecimal timestampSeconds;  // 成片审核定位 · nullable

    private String severity;        // critical | suggestion | positive
    private String content;
    private List<Long> mentionedUserIds;   // UX-10

    private Boolean resolved;
    private OffsetDateTime resolvedAt;
    private Long resolvedBy;

    private Long authorId;
    private Boolean isDeleted;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    // JOIN 字段
    private String authorName;
}
