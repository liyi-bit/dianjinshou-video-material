package com.reels.module.asset.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * A3 素材列表查询的扁平行(后加 JOIN user_account 拿 creator name)。
 */
@Data
public class AssetListRow {
    private Long id;
    private String assetId;
    private String title;
    private String description;
    private String thumbnailUrl;
    private Integer duration;
    private String resolution;
    private Long fileSize;
    private String format;
    private java.math.BigDecimal rating;
    /** PG TEXT[] → String[] via pgjdbc */
    private String[] tags;
    private String analysisStatus;
    private String transcriptStatus;
    private String reviewStatus;
    private String sourceType;
    private String sourceUrl;
    private Long createdById;
    private String createdByName;
    private OffsetDateTime createdAt;

    /** 累计下载次数 */
    private Long downloadCount;

    // ── P3.7 · 列表卡片轻量展示用(完整字段在 AssetDetailRow)──
    private Long likeCount;
    private Long commentCount;
    private String authorName;
}
