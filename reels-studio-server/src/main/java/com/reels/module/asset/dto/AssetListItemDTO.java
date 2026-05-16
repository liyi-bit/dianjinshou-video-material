package com.reels.module.asset.dto;

import com.reels.module.asset.entity.AssetListRow;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Data
public class AssetListItemDTO {
    private Long id;
    private String assetId;
    private String title;
    private String description;
    private String thumbnailUrl;
    private Integer duration;
    private String resolution;
    private Long fileSize;
    private String format;
    private BigDecimal rating;
    private List<String> tags;

    /** D6:AI 自动分析状态 —— 严格用这个字段名,禁止 analyzeStatus */
    private String analysisStatus;

    /** V28:口播稿(P1) 独立状态，与 analysisStatus 解耦 */
    private String transcriptStatus;

    /** 人工拉片状态 */
    private String reviewStatus;

    private String sourceType;
    private String sourceUrl;
    private CreatedBy createdBy;
    private OffsetDateTime createdAt;

    // ── P3.7 · 列表卡片轻量社交指标(完整字段在 Detail DTO)──
    private Long likeCount;
    private Long commentCount;
    private String authorName;

    /** 累计下载次数 */
    private Long downloadCount;

    @Data
    public static class CreatedBy {
        private Long id;
        private String name;
    }

    public static AssetListItemDTO from(AssetListRow r) {
        AssetListItemDTO d = new AssetListItemDTO();
        d.id = r.getId();
        d.assetId = r.getAssetId();
        d.title = r.getTitle();
        d.description = r.getDescription();
        d.thumbnailUrl = r.getThumbnailUrl();
        d.duration = r.getDuration();
        d.resolution = r.getResolution();
        d.fileSize = r.getFileSize();
        d.format = r.getFormat();
        d.rating = r.getRating();
        d.tags = r.getTags() == null ? List.of() : List.of(r.getTags());
        d.analysisStatus = r.getAnalysisStatus();
        d.transcriptStatus = r.getTranscriptStatus();
        d.reviewStatus = r.getReviewStatus();
        d.sourceType = r.getSourceType();
        d.sourceUrl = r.getSourceUrl();
        CreatedBy cb = new CreatedBy();
        cb.setId(r.getCreatedById());
        cb.setName(r.getCreatedByName());
        d.createdBy = cb;
        d.createdAt = r.getCreatedAt();
        // P3.7
        d.likeCount = r.getLikeCount();
        d.commentCount = r.getCommentCount();
        d.authorName = r.getAuthorName();
        d.downloadCount = r.getDownloadCount();
        return d;
    }
}
