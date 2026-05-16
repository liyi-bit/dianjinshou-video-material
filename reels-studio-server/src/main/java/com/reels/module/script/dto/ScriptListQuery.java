package com.reels.module.script.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * GET /api/v1/scripts 查询参数聚合。
 */
@Data
public class ScriptListQuery {

    @Pattern(regexp = "draft|pending_review|in_review|approved|conditional|rejected",
             message = "status 非法")
    private String status;

    private Long creatorId;

    private String category;

    private String keyword;

    @Min(1)
    private Integer page = 1;

    @Min(1) @Max(200)
    private Integer size = 30;

    /** 默认 "updatedAt:desc",白名单:updatedAt/createdAt/title · service 层解析 */
    private String sort = "updatedAt:desc";

    private java.time.LocalDate createdAfter;

    private java.time.LocalDate createdBefore;
}
