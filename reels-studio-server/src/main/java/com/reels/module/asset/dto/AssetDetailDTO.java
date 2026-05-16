package com.reels.module.asset.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.reels.module.asset.entity.AssetDetailRow;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * GET /api/v1/assets/{id} 响应体。
 *
 * 字段集 = AssetListItemDTO 全字段 + 详情扩展(playbackUrl/updatedAt/notes/folders/mimeType/width/height)。
 *
 * 不变约束:
 *   - D6:analysisStatus / reviewStatus 字段名锁死,禁止 analyzeStatus
 *   - F5:跨租户走 404005,不在 DTO 层暴露
 *   - playbackUrl 是 presigned URL(MinIO upload 类资产)或外站直链(url 导入),
 *     由 AssetPresigner 决定,非空时 video.js 可直接 src({src,type:mimeType})
 *
 * 与 fe→be handoff 的差异说明(详情见 backend ack 段):
 *   - folderIds / folders 是单元素数组(M1 阶段 asset.folder_id 单值,M3 改造 8 增量后变多值)
 *   - videoCodec / audioCodec 暂未持久化(DB schema 无对应列),响应体直接省略
 */
@Data
public class AssetDetailDTO {

    // ---- 列表 DTO 同名字段 ----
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
    private AssetListItemDTO.CreatedBy createdBy;
    private OffsetDateTime createdAt;

    // ---- 详情扩展字段 ----
    private OffsetDateTime updatedAt;
    private String notes;
    private Integer width;
    private Integer height;
    private String mimeType;
    private String playbackUrl;

    /** V8 + M1-012 P0:ffprobe 解析后写入,NULL = 未跑过 P0 */
    private String videoCodec;
    private String audioCodec;

    /** V6 + M1-012:当前已完成到哪一级(NULL / P0 / P1 / P2),与 analysisStatus 组合判断。 */
    private String analysisLevel;

    /** V6 + M1-012:P1 Whisper 完整 SRT 文本,前端可直接渲染字幕 Tab。NULL = 未跑 P1。 */
    private String srtContent;

    // ---- P2 视觉分析结果(从 ai_analysis_result 表 JOIN) ----
    /** P2 千问 VL 生成的标签列表 */
    private List<String> visionTags;
    /** P2 千问 VL 生成的视频摘要 */
    private String visionSummary;
    /** P2 原始 JSON（完整结构化结果） */
    private String visionRaw;
    /** P2 FFmpeg 提取的关键帧 MinIO 公共 URL 列表(5 张),供前端做关键帧时间轴。 */
    private List<String> keyframeUrls;

    // ---- P3.7 · 浏览器插件采集回填的社交指标 + 作者元数据 ----
    /** 点赞数 */
    private Long likeCount;
    /** 评论数 */
    private Long commentCount;
    /** 分享数 */
    private Long shareCount;
    /** 收藏数 · 前端字段名为 bookmarkCount(对齐 AssetInfoSidebar.vue 已用引用) */
    @JsonProperty("bookmarkCount")
    private Long favoriteCount;
    /** 播放数(部分平台 web 端不暴露) */
    private Long playCount;
    /** 原作者昵称 */
    private String authorName;
    /** 原作者唯一 ID */
    private String authorId;
    /** 原作者头像 URL */
    private String authorAvatarUrl;
    /** 原视频发布时间 */
    private OffsetDateTime publishedAt;

    /** 累计下载次数 */
    private Long downloadCount;

    private List<Long> folderIds;
    private List<FolderRef> folders;

    @Data
    public static class FolderRef {
        private Long id;
        private String name;
        private String path;
    }

    public static AssetDetailDTO from(AssetDetailRow r, String playbackUrl, String mimeType) {
        AssetDetailDTO d = new AssetDetailDTO();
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

        AssetListItemDTO.CreatedBy cb = new AssetListItemDTO.CreatedBy();
        cb.setId(r.getCreatedById());
        cb.setName(r.getCreatedByName());
        d.createdBy = cb;
        d.createdAt = r.getCreatedAt();
        d.updatedAt = r.getUpdatedAt();

        d.notes = r.getNotes();
        d.width = r.getWidth();
        d.height = r.getHeight();
        d.mimeType = mimeType;
        d.playbackUrl = playbackUrl;
        d.videoCodec = r.getVideoCodec();
        d.audioCodec = r.getAudioCodec();
        d.analysisLevel = r.getAnalysisLevel();
        d.srtContent = r.getSrtContent();

        // P3.7
        d.likeCount = r.getLikeCount();
        d.commentCount = r.getCommentCount();
        d.shareCount = r.getShareCount();
        d.favoriteCount = r.getFavoriteCount();
        d.playCount = r.getPlayCount();
        d.authorName = r.getAuthorName();
        d.authorId = r.getAuthorId();
        d.authorAvatarUrl = r.getAuthorAvatarUrl();
        d.publishedAt = r.getPublishedAt();
        d.downloadCount = r.getDownloadCount();

        if (r.getFolderId() != null) {
            d.folderIds = List.of(r.getFolderId());
            FolderRef fr = new FolderRef();
            fr.setId(r.getFolderId());
            fr.setName(r.getFolderName());
            fr.setPath(r.getFolderPath());
            d.folders = List.of(fr);
        } else {
            d.folderIds = List.of();
            d.folders = List.of();
        }
        return d;
    }
}
