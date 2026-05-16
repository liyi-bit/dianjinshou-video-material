package com.reels.module.finals.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * V16 final_asset_usage 关联表行。
 * JOIN asset 的字段在 service 层 map 时填充。
 */
@Data
public class FinalAssetUsageRow {
    private Long id;
    private Long finalId;
    private Long assetId;
    private String source;       // script / manual / auto
    private OffsetDateTime createdAt;

    // JOIN asset 字段(listByFinalId 填充)
    private String assetCode;        // asset.asset_id · AST-YYYY-MM-XXXXX
    private String assetTitle;
    private String thumbnailUrl;
    private Integer duration;
}
