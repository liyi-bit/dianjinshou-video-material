package com.reels.module.finals.dto;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * POST /api/v1/finals/{id}/submit-review 响应体。
 */
@Data
public class SubmitFinalReviewResponseDTO {
    private Long id;
    private String finalId;
    private String status;
    private String reviewId;         // REV-YYYY-MM-XXXXX
    private OffsetDateTime submittedAt;
}
