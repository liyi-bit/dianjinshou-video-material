package com.reels.module.dashboard.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * GET /api/v1/dashboard/trend 响应 · 按日粒度 buckets。
 */
@Data
public class TrendDTO {

    private String metric;
    private String range;
    private String unit;                  // "count" | "bytes"
    private OffsetDateTime startAt;
    private OffsetDateTime endAt;
    private List<Bucket> buckets;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Bucket {
        private OffsetDateTime ts;
        private Long value;
    }
}
