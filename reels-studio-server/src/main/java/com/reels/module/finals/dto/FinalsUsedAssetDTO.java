package com.reels.module.finals.dto;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * 素材引用项,嵌入 FinalsDetailDTO.usedAssets 和 GET /finals/{id}/assets 端点。
 */
@Data
public class FinalsUsedAssetDTO {
    private Long id;              // final_asset_usage.id
    private Long assetId;
    private String assetCode;     // AST-YYYY-MM-XXXXX
    private String title;
    private String thumbnailUrl;  // presigned
    private Integer duration;
    private String source;        // script / manual / auto
    private OffsetDateTime usageCreatedAt;
}
