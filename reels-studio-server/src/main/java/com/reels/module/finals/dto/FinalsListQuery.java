package com.reels.module.finals.dto;

import lombok.Data;

/**
 * GET /api/v1/finals 查询参数。
 */
@Data
public class FinalsListQuery {
    private String status;       // draft|pending_review|approved|rejected|published|archived
    private Long scriptId;
    private Long creatorId;
    private String keyword;
    private Integer page;
    private Integer size;
    private String sort;         // updatedAt:desc(默认) / createdAt:desc / title:asc 等
    private java.time.LocalDate createdAfter;

    private java.time.LocalDate createdBefore;
}
