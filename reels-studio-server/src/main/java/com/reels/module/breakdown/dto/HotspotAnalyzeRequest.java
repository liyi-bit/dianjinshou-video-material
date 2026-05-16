package com.reels.module.breakdown.dto;

import lombok.Data;

/**
 * POST /api/v1/breakdown/{assetId}/hotspot-analyze 可选 body。
 * 若给定 startMs / endMs,则只分析该区间内的帧;否则全片分析(旧行为)。
 */
@Data
public class HotspotAnalyzeRequest {
    private Integer startMs;
    private Integer endMs;
    /** true = 重跑时保留现有 AI 爆点,追加新的;false/null = 默认行为,清掉同区间旧 AI 爆点后写入。 */
    private Boolean keepExisting;
}
