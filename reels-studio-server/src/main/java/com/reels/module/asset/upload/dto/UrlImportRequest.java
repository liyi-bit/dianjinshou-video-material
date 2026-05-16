package com.reels.module.asset.upload.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class UrlImportRequest {
    @NotBlank
    @Size(max = 1000)
    private String url;

    @NotNull
    private Long libraryId;

    private Long folderId;

    /**
     * 浏览器插件 P3.5 起：可选,真实可下载的视频直链(由 main-world fetch hook 抓取)。
     * 不为空时 fetcher 直接 GET 这个 URL,跳过 yt-dlp,速度和稳定性都比解析页面 URL 强。
     */
    @Size(max = 2000)
    private String directUrl;

    /** 浏览器插件提供的标题,优先于 deriveTitleFromUrl 的兜底。抖音 desc 可能 >200 字符,放宽到 500。 */
    @Size(max = 500)
    private String title;

    /** 浏览器插件提供的封面 URL(抖音/小红书的封面 CDN 地址)。 */
    @Size(max = 1000)
    private String thumbnailUrl;

    // ── P3.7 · 社交指标 + 作者元数据(全部可选,缺失走 DB 默认 0/NULL)──
    private Long likeCount;
    private Long commentCount;
    private Long shareCount;
    private Long favoriteCount;
    private Long playCount;
    @Size(max = 120) private String authorName;
    @Size(max = 120) private String authorId;
    @Size(max = 500) private String authorAvatarUrl;
    /** 原视频发布时间。Jackson 自动 parse ISO8601(插件传 .toISOString())。 */
    private OffsetDateTime publishedAt;

    /**
     * @deprecated 2026-04-11 调整 4 反转(TASK-M1-019)。服务端已忽略。见 {@link CompleteUploadRequest#autoAnalyze}。
     */
    @Deprecated
    private Boolean autoAnalyze;
}
