package com.reels.module.review.dto;

import lombok.Data;

@Data
public class VerdictResponseDTO {
    private Long id;
    private String reviewId;
    private String status;
    private String verdict;
    private Integer score;            // V29 · 审核评分 1-5,可空
    private Integer resolvedComments;
    private Integer totalComments;
    private Integer unresolvedCritical;
}
