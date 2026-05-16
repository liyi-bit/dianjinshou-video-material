package com.reels.module.script.dto;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * POST /scripts/{id}/submit-review 响应。
 * M2-007 起 reviewId 返真值(业务码 REV-YYYY-MM-XXXXX)· M2-002 时期为 null。
 */
@Data
public class SubmitReviewResponseDTO {
    private Long id;
    private String scriptId;
    private String status;           // "pending_review"
    private String version;
    private OffsetDateTime submittedAt;
    private String reviewId;         // REV-YYYY-MM-XXXXX · M2-007 补全
}
