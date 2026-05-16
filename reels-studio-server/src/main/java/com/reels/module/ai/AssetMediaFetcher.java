package com.reels.module.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reels.common.BusinessException;
import com.reels.common.ErrorCode;
import com.reels.config.AiInfraProperties;
import com.reels.infrastructure.storage.StorageClient;
import com.reels.infrastructure.storage.StorageClientFactory;
import com.reels.module.asset.entity.Asset;
import com.reels.module.asset.mapper.AssetWriteMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 把对象存储上的 asset 下载到本地临时文件,供 FFmpeg 处理 · M1-012 骨架。
 * 支持 MinIO 和 COS 两种后端(通过 StorageClientFactory 自动路由)。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AssetMediaFetcher {

    private final StorageClientFactory storageFactory;
    private final AiInfraProperties aiInfraProperties;
    private final AssetWriteMapper assetWriteMapper;

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(30))
            .build();
    private static final Duration DIRECT_DOWNLOAD_TIMEOUT = Duration.ofMinutes(5);

    /** 文件级下载锁：防止多个 Worker 同时下载同一素材导致 .part.minio 临时文件竞态 */
    private static final ConcurrentHashMap<String, ReentrantLock> DOWNLOAD_LOCKS = new ConcurrentHashMap<>();

    private static final ObjectMapper JSON = new ObjectMapper();

    public Path fetchToLocal(Asset asset) {
        if (asset == null) {
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }

        // URL 导入的 asset：storageUrl 为空，需要从 sourceUrl 下载
        if ((asset.getStorageUrl() == null || asset.getStorageUrl().isBlank())
                && "url".equals(asset.getSourceType())
                && asset.getSourceUrl() != null && !asset.getSourceUrl().isBlank()) {
            return fetchFromExternalUrl(asset);
        }

        if (asset.getStorageUrl() == null || asset.getStorageUrl().isBlank()) {
            log.warn("[fetcher] asset has no storageUrl: {}", asset.getId());
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }

        // 优先用当前租户的 client 解析 key
        StorageClient storage = storageFactory.getForCurrentTenant();
        String objectKey = storage.extractKey(asset.getStorageUrl());

        // 如果当前租户 client 无法识别 URL，再试全局 client
        if (objectKey == null) {
            StorageClient global = storageFactory.getGlobal();
            objectKey = global.extractKey(asset.getStorageUrl());
            if (objectKey != null) {
                storage = global;
            }
        }

        // 最后兜底：尝试 legacy MinIO（切换到 COS 后老数据的 MinIO URL 仍可读）
        if (objectKey == null) {
            StorageClient legacy = storageFactory.getLegacy();
            if (legacy != null) {
                objectKey = legacy.extractKey(asset.getStorageUrl());
                if (objectKey != null) {
                    log.info("[fetcher] resolved via legacy minio assetId={} url={}",
                            asset.getId(), asset.getStorageUrl());
                    storage = legacy;
                }
            }
        }

        if (objectKey == null) {
            log.warn("[fetcher] cannot resolve objectKey from storageUrl: {}", asset.getStorageUrl());
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }

        Path workDir = Path.of(aiInfraProperties.getFfmpeg().getWorkDir(), "assets").toAbsolutePath();
        try {
            Files.createDirectories(workDir);
        } catch (Exception e) {
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }

        String ext = asset.getFormat() == null || asset.getFormat().isBlank()
                ? "bin" : asset.getFormat();
        Path local = workDir.resolve(asset.getAssetId() + "." + ext);

        // 文件级锁：同一素材多个 Worker 同时下载时，后者等待前者完成后直接复用已下载的文件
        String lockKey = local.toAbsolutePath().toString();
        ReentrantLock lock = DOWNLOAD_LOCKS.computeIfAbsent(lockKey, k -> new ReentrantLock());
        lock.lock();
        try {
            if (Files.exists(local) && Files.size(local) > 0) {
                log.info("[fetcher] reuse cached file assetId={} local={}", asset.getId(), local);
            } else {
                storage.downloadToFile(objectKey, local);
                log.info("[fetcher] downloaded assetId={} key={} local={}", asset.getId(), objectKey, local);
            }
        } catch (Exception e) {
            log.error("[fetcher] download failed assetId={} key={}", asset.getId(), objectKey, e);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        } finally {
            lock.unlock();
            // 只在无其他线程等待时才移除锁条目，防止 remove 后另一线程立即 computeIfAbsent
            // 创建新锁导致并发下载。hasQueuedThreads() 在 unlock 后检查仍安全。
            DOWNLOAD_LOCKS.computeIfPresent(lockKey, (k, v) -> v.hasQueuedThreads() ? v : null);
        }
        return local;
    }

    /**
     * 从 storage_url 反推 objectKey(供 AiAnalysisPipeline 内部使用)。
     * 保留此方法维持旧调用兼容,内部委托给 StorageClientFactory。
     */
    public String resolveObjectKey(String storageUrl) {
        StorageClient storage = storageFactory.getForCurrentTenant();
        String key = storage.extractKey(storageUrl);
        if (key != null) return key;
        key = storageFactory.getGlobal().extractKey(storageUrl);
        if (key != null) return key;
        // legacy MinIO 兜底
        StorageClient legacy = storageFactory.getLegacy();
        if (legacy != null) {
            key = legacy.extractKey(storageUrl);
            if (key != null) return key;
        }
        log.warn("[fetcher] cannot resolve objectKey from storageUrl: {}", storageUrl);
        throw ErrorCode.AI_PROCESS_FAILED.toException();
    }

    /**
     * 从外部 URL 下载视频到本地，下载完成后上传到 MinIO 并更新 asset.storageUrl。
     *
     * <p>流程：
     * <ol>
     *   <li>命中 yt-dlp 白名单(抖音/B站/小红书/...) → 让 yt-dlp 直接下载到本地(自动处理 DASH 合并 / cookies / Header)</li>
     *   <li>否则把 sourceUrl 当直链 mp4 用 Java HttpClient GET</li>
     *   <li>本地文件 → 上传 MinIO → 写回 storage_url / file_size / format</li>
     * </ol></p>
     */
    private Path fetchFromExternalUrl(Asset asset) {
        Path workDir = Path.of(aiInfraProperties.getFfmpeg().getWorkDir(), "assets").toAbsolutePath();
        try {
            Files.createDirectories(workDir);
        } catch (Exception e) {
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }

        AiInfraProperties.Ytdlp cfg = aiInfraProperties.getYtdlp();
        Path local;
        String ext;

        // P3.5:浏览器插件已经抓到真实直链(抖音 play_addr / 小红书 master_url 等),
        // 这条路最快最稳——直接 GET,完全跳过 yt-dlp 和 cookies。
        String directUrl = asset.getDirectUrl();
        if (directUrl != null && !directUrl.isBlank()) {
            log.info("[fetcher] direct URL provided by extension, bypassing yt-dlp: {}", directUrl);
            ext = guessExtFromUrl(directUrl);
            local = workDir.resolve(asset.getAssetId() + "." + ext);
            downloadDirectWithReferer(directUrl, asset.getSourceUrl(), local);
        } else if (cfg.isEnabled() && shouldUseYtdlp(asset.getSourceUrl(), cfg.getHostWhitelist())) {
            local = downloadWithYtdlp(asset, workDir, cfg);
            if (local == null) {
                log.warn("[fetcher][ytdlp] failed, fallback to direct GET: {}", asset.getSourceUrl());
                ext = guessExtFromUrl(asset.getSourceUrl());
                local = workDir.resolve(asset.getAssetId() + "." + ext);
                downloadDirect(asset.getSourceUrl(), local);
            } else {
                ext = guessLocalExt(local);
            }
        } else {
            ext = guessExtFromUrl(asset.getSourceUrl());
            local = workDir.resolve(asset.getAssetId() + "." + ext);
            downloadDirect(asset.getSourceUrl(), local);
        }

        long downloaded;
        try {
            downloaded = Files.size(local);
        } catch (Exception e) {
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
        log.info("[fetcher] downloaded {} bytes from URL, assetId={}", downloaded, asset.getAssetId());

        if (downloaded > 0) {
            assetWriteMapper.updateFileSize(asset.getId(), downloaded);
        }

        // 上传到对象存储（当前租户配置的存储后端：MinIO 或 COS）
        try {
            String objectKey = "assets/videos/" + asset.getAssetId() + "." + ext;
            StorageClient storage = storageFactory.getForCurrentTenant();
            try (InputStream fileIn = Files.newInputStream(local)) {
                storage.put(objectKey, fileIn, downloaded, "video/" + ext);
            }
            String storageUrl = storage.publicUrl(objectKey);
            assetWriteMapper.updateStorageUrl(asset.getId(), storageUrl);
            asset.setStorageUrl(storageUrl);
            asset.setFormat(ext);
            log.info("[fetcher] uploaded to {} assetId={} key={}",
                    storage.getType(), asset.getAssetId(), objectKey);
        } catch (Exception e) {
            log.warn("[fetcher] MinIO upload failed (local file still usable): {}", e.getMessage());
        }

        return local;
    }

    /**
     * 带 Referer 的直链下载,专给浏览器插件抓到的抖音/小红书 CDN 用——
     * 这些 CDN 校验 Referer,缺了就 403。
     */
    private void downloadDirectWithReferer(String directUrl, String pageUrl, Path local) {
        log.info("[fetcher] direct GET (with referer) {}", directUrl);
        try {
            String referer = pickReferer(pageUrl, directUrl);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(directUrl))
                    .timeout(DIRECT_DOWNLOAD_TIMEOUT)
                    .header("User-Agent",
                            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                                    + "(KHTML, like Gecko) Chrome/124.0 Safari/537.36")
                    .header("Referer", referer)
                    .GET()
                    .build();
            HttpResponse<Path> resp = sendToFile(req, local);
            if (resp.statusCode() >= 400) {
                log.warn("[fetcher] HTTP {} from direct URL: {}", resp.statusCode(), directUrl);
                throw new BusinessException(ErrorCode.AI_PROCESS_FAILED.code(),
                        "CDN 拒绝下载 (HTTP " + resp.statusCode() + ")。可能直链已过期或 Referer 校验失败,请重新打开视频页让插件重新抓直链");
            }
            String ct = resp.headers().firstValue("content-type").orElse("").toLowerCase();
            if (ct.startsWith("text/") || ct.contains("html") || ct.contains("json") || ct.contains("xml")) {
                log.warn("[fetcher] direct URL response is not a video: content-type={} url={}", ct, directUrl);
                throw new BusinessException(ErrorCode.AI_PROCESS_FAILED.code(),
                        "下载到的不是视频(content-type=" + ct + "),直链可能已失效");
            }
        } catch (BusinessException be) {
            throw be;
        } catch (Exception e) {
            log.error("[fetcher] direct (referer) download failed: {}", directUrl, e);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
    }

    /** 给 CDN 用的 Referer:优先用页面 URL,没有就用 direct URL 的 host 根。 */
    private static String pickReferer(String pageUrl, String directUrl) {
        if (pageUrl != null && pageUrl.startsWith("http")) return pageUrl;
        try {
            URI u = URI.create(directUrl);
            return u.getScheme() + "://" + u.getHost() + "/";
        } catch (Exception e) {
            return "https://www.douyin.com/";
        }
    }

    /** 直链 GET 下载到指定路径。 */
    private void downloadDirect(String url, Path local) {
        log.info("[fetcher] direct GET {}", url);
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(DIRECT_DOWNLOAD_TIMEOUT)
                    .header("User-Agent", "ReelsStudio/1.0")
                    .GET()
                    .build();
            HttpResponse<Path> resp = sendToFile(req, local);
            if (resp.statusCode() >= 400) {
                log.warn("[fetcher] HTTP {} from URL: {}", resp.statusCode(), url);
                throw ErrorCode.AI_PROCESS_FAILED.toException();
            }
            // 检测 Content-Type:HTML/JSON 一定不是视频,提前抛清晰错误避免把 HTML 当 mp4 走完整流程
            String ct = resp.headers().firstValue("content-type").orElse("").toLowerCase();
            if (ct.startsWith("text/") || ct.contains("html") || ct.contains("json") || ct.contains("xml")) {
                log.warn("[fetcher] response is not a video: content-type={} url={}", ct, url);
                throw new BusinessException(ErrorCode.AI_PROCESS_FAILED.code(),
                        "下载到的不是视频(content-type=" + ct + "),通常因为 URL 是网页而非直链。请用浏览器插件在单条视频详情页采集");
            }
        } catch (BusinessException be) {
            throw be;
        } catch (Exception e) {
            log.error("[fetcher] direct download failed: {}", url, e);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
    }

    private HttpResponse<Path> sendToFile(HttpRequest req, Path local) throws Exception {
        Files.deleteIfExists(local);
        try {
            return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofFile(local))
                    .orTimeout(DIRECT_DOWNLOAD_TIMEOUT.toSeconds(), TimeUnit.SECONDS)
                    .join();
        } catch (CompletionException e) {
            Files.deleteIfExists(local);
            Throwable cause = e.getCause();
            if (cause instanceof TimeoutException) {
                throw new BusinessException(ErrorCode.AI_PROCESS_FAILED.code(),
                        "视频下载超时(" + DIRECT_DOWNLOAD_TIMEOUT.toSeconds() + "s),CDN 下载较慢、直链可能已过期或 CDN 无响应,请刷新视频页后重新采集");
            }
            if (cause instanceof Exception ex) throw ex;
            throw e;
        }
    }

    /**
     * 调 yt-dlp 直接把视频下到本地。yt-dlp 会自动选 best、合并 DASH 分轨、带正确 cookies/Referer。
     * 输出路径用 -o 指定为 {workDir}/{assetId}.{ext},yt-dlp 会自动决定 ext(可能 mp4/webm/mkv)。
     * @return 下载好的本地文件 Path,失败返回 null
     */
    private Path downloadWithYtdlp(Asset asset, Path workDir, AiInfraProperties.Ytdlp cfg) {
        // -o 用 %(ext)s 占位让 yt-dlp 自己填扩展名
        String outTemplate = workDir.resolve(asset.getAssetId() + ".%(ext)s").toString();
        List<String> cmd = new ArrayList<>();
        cmd.add(cfg.getBinary());
        cmd.add("--no-warnings");
        cmd.add("--no-playlist");
        cmd.add("--no-progress");
        cmd.add("--restrict-filenames");
        cmd.add("--merge-output-format"); cmd.add("mp4");
        cmd.add("-f"); cmd.add("bv*+ba/best");
        cmd.add("-o"); cmd.add(outTemplate);
        if (cfg.getCookiesFile() != null && !cfg.getCookiesFile().isBlank()) {
            cmd.add("--cookies"); cmd.add(cfg.getCookiesFile());
        }
        // 用 --print after_move:filepath 让 yt-dlp 把最终文件路径打到 stdout,省得我们自己 glob
        cmd.add("--print"); cmd.add("after_move:filepath");
        cmd.add(asset.getSourceUrl());

        log.info("[fetcher][ytdlp] download cmd: {}", String.join(" ", cmd));
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(false).start();
            byte[] outBytes;
            byte[] errBytes;
            try (InputStream in = p.getInputStream()) { outBytes = in.readAllBytes(); }
            try (InputStream in = p.getErrorStream()) { errBytes = in.readAllBytes(); }
            boolean done = p.waitFor(cfg.getTimeoutSeconds(), TimeUnit.SECONDS);
            if (!done) {
                p.destroyForcibly();
                log.warn("[fetcher][ytdlp] timeout after {}s: {}", cfg.getTimeoutSeconds(), asset.getSourceUrl());
                return null;
            }
            String stderr = new String(errBytes, StandardCharsets.UTF_8).trim();
            String stdout = new String(outBytes, StandardCharsets.UTF_8).trim();
            if (p.exitValue() != 0) {
                log.warn("[fetcher][ytdlp] exit={} stderr={}", p.exitValue(), stderr);
                return null;
            }
            // stdout 最后一行是 after_move:filepath 的输出
            String filePath = stdout;
            int lastNl = stdout.lastIndexOf('\n');
            if (lastNl >= 0) filePath = stdout.substring(lastNl + 1).trim();
            if (filePath.isEmpty()) {
                log.warn("[fetcher][ytdlp] no filepath in stdout, stderr={}", stderr);
                return null;
            }
            Path local = Path.of(filePath);
            if (!Files.exists(local)) {
                log.warn("[fetcher][ytdlp] reported file not found: {}", filePath);
                return null;
            }
            log.info("[fetcher][ytdlp] downloaded {}", local);
            return local;
        } catch (Exception e) {
            log.warn("[fetcher][ytdlp] exception: {}", e.getMessage());
            return null;
        }
    }

    private static boolean shouldUseYtdlp(String url, List<String> whitelist) {
        if (whitelist == null || whitelist.isEmpty()) return true;
        try {
            String host = URI.create(url).getHost();
            if (host == null) return false;
            host = host.toLowerCase(Locale.ROOT);
            for (String w : whitelist) {
                String pat = w.toLowerCase(Locale.ROOT);
                if (host.equals(pat) || host.endsWith("." + pat)) return true;
            }
        } catch (Exception e) {
            return false;
        }
        return false;
    }

    private static String guessLocalExt(Path local) {
        String name = local.getFileName().toString();
        int i = name.lastIndexOf('.');
        return i < 0 ? "mp4" : name.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    private static String guessExtFromUrl(String url) {
        String path = url.replaceAll("\\?.*", "").replaceAll("#.*", "");
        int lastDot = path.lastIndexOf('.');
        if (lastDot > 0) {
            String ext = path.substring(lastDot + 1).toLowerCase();
            if (ext.matches("mp4|webm|mkv|mov|flv|avi|ts")) return ext;
        }
        return "mp4";
    }
}
