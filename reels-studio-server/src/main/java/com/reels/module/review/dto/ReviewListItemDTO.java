package com.reels.module.review.dto;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class ReviewListItemDTO {
    private Long id;
    private String reviewId;
    private String targetType;
    private Long targetId;
    private String targetTitle;
    private String targetVersion;

    private Long submitterId;
    private String submitterName;
    private Long reviewerId;
    private String reviewerName;

    private String urgency;
    private String status;
    private String verdict;
    private Integer score;            // V29 · 审核评分 1-5,可空
    private Integer totalComments;
    private Integer resolvedComments;
    private String note;

    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
