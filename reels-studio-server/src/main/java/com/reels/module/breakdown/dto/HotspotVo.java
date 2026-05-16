package com.reels.module.breakdown.dto;

import lombok.Data;

@Data
public class HotspotVo {
    private String hotspotId;
    private Long assetId;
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
    private String source;
}
