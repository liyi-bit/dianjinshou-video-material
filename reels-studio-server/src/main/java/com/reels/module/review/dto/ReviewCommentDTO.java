package com.reels.module.review.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Data
public class ReviewCommentDTO {
    private Long id;
    private Long reviewId;
    private Long parentCommentId;

    private Integer shotIndex;
    private BigDecimal timestampSeconds;

    private String severity;
    private String content;
    private List<Long> mentionedUserIds;

    private Boolean resolved;
    private OffsetDateTime resolvedAt;
    private Long resolvedBy;

    private Long authorId;
    private String authorName;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
