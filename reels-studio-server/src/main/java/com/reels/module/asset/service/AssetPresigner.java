package com.reels.module.asset.service;

import com.reels.infrastructure.storage.StorageClientFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;

/**
 * 给详情面板 / 列表的视频 / 封面 URL 做归一化，使其永久可访问。
 *
 * <p>历史上用 presign（1 小时过期）+ bucket 私有的组合，插件采集场景下
 * 前端 URL 会在 1 小时后失效，且经 nginx 反代时 Host 被改写导致签名校验失败。
 * 改造后 MinIO bucket 启动时设为 public-read（见 MinioBucketPolicyInit），
 * 这里统一走 rewriteToPublicUrl 返回内部存储的永久直链；
 * 外站直链（插件未下载到本地的资源）原样透传。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AssetPresigner {

    private static final Map<String, String> FORMAT_TO_MIME = Map.of(
            "mp4", "video/mp4",
            "mov", "video/quicktime",
            "mkv", "video/x-matroska",
            "webm", "video/webm",
            "avi", "video/x-msvideo",
            "flv", "video/x-flv",
            "m4v", "video/x-m4v"
    );

    private final StorageClientFactory storageFactory;

    /**
     * 返回详情面板可播放的 URL。
     *
     * <p>改造后 bucket 匿名只读，直接返回 publicUrl，永不过期；
     * 外站直链（插件未落库到 MinIO 的场景）原样透传。</p>
     *
     * @param sourceType 'upload' / 'plugin' / 'watch_dir' / 'url'（保留参数兼容，不再用作分支）
     * @param storageUrl asset.storage_url 列原值
     */
    public String buildPlaybackUrl(String sourceType, String storageUrl) {
        if (storageUrl == null || storageUrl.isBlank()) return null;
        return storageFactory.rewriteToPublicUrl(storageUrl);
    }

    /**
     * 将 asset.thumbnail_url 归一化为浏览器可访问的 URL（永久直链）。
     *
     * <p>外站缩略图（extractKey 无法识别）原样返回。</p>
     */
    public String buildThumbnailUrl(String thumbnailUrl) {
        if (thumbnailUrl == null || thumbnailUrl.isBlank()) return null;
        return storageFactory.rewriteToPublicUrl(thumbnailUrl);
    }

    /** 从 format 列推 mimeType。 */
    public String mimeTypeFor(String format) {
        if (format == null || format.isBlank()) return "video/mp4";
        return FORMAT_TO_MIME.getOrDefault(format.toLowerCase(Locale.ROOT), "video/mp4");
    }
}
