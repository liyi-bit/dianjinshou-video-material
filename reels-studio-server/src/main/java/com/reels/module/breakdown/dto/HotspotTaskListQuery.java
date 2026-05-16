package com.reels.module.breakdown.dto;

import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * V28 · GET /api/v1/breakdown/hotspot-tasks query 参数。对齐 AiParseTaskListQuery。
 */
@Data
public class HotspotTaskListQuery {
    /** 逗号分隔的 status 白名单 · 允许 pending/running/completed/failed。空 → 默认 pending+running+failed。 */
    @Pattern(regexp = "[a-z,]*", message = "status 非法")
    private String status;

    private Integer page;
    private Integer pageSize;
}
