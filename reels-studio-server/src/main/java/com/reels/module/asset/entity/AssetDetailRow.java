package com.reels.module.asset.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * GET /api/v1/assets/{id} 详情查询的扁平行。
 * 列表行 + 详情扩展字段 + LEFT JOIN folder 单条结果。
 *
 * 多归属文件夹是 F2 改造 8 的 M3 增量,M1 阶段 asset.folder_id 是单值,
 * 所以本行只承载主文件夹一条;DTO 层把它包成单元素数组保持契约形状。
 */
@Data
public class AssetDetailRow {
    private Long id;
    private String assetId;
    private String title;
    private String description;
    private String notes;
    private String thumbnailUrl;
    private String storageUrl;
    private Integer duration;
    private Integer width;
    private Integer height;
    private String resolution;
    private Long fileSize;
    private String format;
    private BigDecimal rating;
    private String[] tags;
    private String analysisStatus;
    private String transcriptStatus;
    private String reviewStatus;
    private String sourceType;
    private String sourceUrl;
    private Long createdById;
    private String createdByName;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    /** 累计下载次数 */
    private Long downloadCount;

    private Long folderId;
    private String folderName;
    private String folderPath;

    /** V8 起新增,M1-012 P0 ffprobe 写入。NULL 表示未跑过 ffprobe(老数据 / 待 P0)。 */
    private String videoCodec;
    private String audioCodec;

    /** V6 起,M1-012 Pipeline 写入。NULL = 未解析 / P0 / P1 / P2。 */
    private String analysisLevel;

    /** V6 起,M1-012 P1 Whisper 写入(SRT 完整文本)。NULL = 未跑 P1。 */
    private String srtContent;

    // ── P3.7 · V23 浏览器插件采集回填的社交指标 + 作者元数据 ──
    private Long likeCount;
    private Long commentCount;
    private Long shareCount;
    private Long favoriteCount;
    private Long playCount;
    private String authorName;
    private String authorId;
    private String authorAvatarUrl;
    private OffsetDateTime publishedAt;
}
