package com.reels.module.breakdown.dto;

import lombok.Data;

/**
 * POST /api/v1/breakdown/{assetId}/hotspots · 创建手动爆点
 * PATCH /api/v1/breakdown/hotspots/{hotspotId} · 编辑爆点(AI/manual 皆可)
 * 所有字段可空 —— PATCH 语义:null 表示不改。创建时至少需要 startMs / endMs。
 */
@Data
public class HotspotUpsertRequest {
    private Integer startMs;
    private Integer endMs;
    private String title;
    private String category;
    private String productDisplay;
    private String keyElements;
    private String contentStrategy;
    private String productionSkill;
    private String hotspotRelation;
    private String[] tags;
    private Integer score;
}
