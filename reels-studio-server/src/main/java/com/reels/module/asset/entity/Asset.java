package com.reels.module.asset.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Data
public class Asset {
    private Long id;
    private String assetId;
    private Long orgId;
    private Long workspaceId;
    private Long libraryId;
    private Long folderId;
    private String title;
    private String description;
    private String notes;
    private String fileName;
    private String fileMd5;
    private Long fileSize;
    private String format;
    private Integer duration;
    private Integer width;
    private Integer height;
    private String resolution;
    private String storageUrl;
    private String thumbnailUrl;
    private BigDecimal rating;
    private String[] tags;
    private String analysisStatus;
    /** 口播稿(P1) 独立状态；与 analysisStatus 解耦，不影响列表页"已解析"徽章。 */
    private String transcriptStatus;
    private String reviewStatus;
    private String sourceType;
    private String sourceUrl;
    /** P3.5 浏览器插件抓到的真实视频直链,优先于 sourceUrl 下载。 */
    private String directUrl;

    // ── P3.7 · 浏览器插件采集回填的社交指标 + 作者元数据 ──
    /** 点赞数 */
    private Long likeCount;
    /** 评论数 */
    private Long commentCount;
    /** 分享数 */
    private Long shareCount;
    /** 收藏数(前端 DTO 字段名 bookmarkCount) */
    private Long favoriteCount;
    /** 播放数(部分平台不暴露) */
    private Long playCount;
    /** 原作者昵称 */
    private String authorName;
    /** 原作者唯一 ID(douyin sec_uid / xhs user_id) */
    private String authorId;
    /** 原作者头像 URL */
    private String authorAvatarUrl;
    /** 原始视频发布时间 */
    private OffsetDateTime publishedAt;

    /** 累计下载次数,前端 downloadManager 每次 fetch 成功后 +1 */
    private Long downloadCount;

    private Boolean isDeleted;
    private Long createdBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
