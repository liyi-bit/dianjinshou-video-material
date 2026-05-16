package com.reels.module.review.dto;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class StartReviewResponseDTO {
    private Long id;
    private String reviewId;
    private String status;
    private OffsetDateTime startedAt;
}
