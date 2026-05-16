package com.reels.module.review.dto;

import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class ReviewListQuery {
    @Pattern(regexp = "pending|in_review|approved|conditional|rejected", message = "status 非法")
    private String status;

    @Pattern(regexp = "script|final", message = "type 非法")
    private String type;

    @Pattern(regexp = "low|normal|high", message = "urgency 非法")
    private String urgency;

    @Pattern(regexp = "mine_submitted|mine_assigned|all", message = "scope 非法")
    private String scope;

    private Integer page;
    private Integer size;

    @Pattern(regexp = "urgency_created|createdAt:desc|updatedAt:desc", message = "sort 非法")
    private String sort;

    private java.time.LocalDate createdAfter;

    private java.time.LocalDate createdBefore;
}
