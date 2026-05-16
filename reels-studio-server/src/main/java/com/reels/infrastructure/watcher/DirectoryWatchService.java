package com.reels.infrastructure.watcher;

import com.reels.common.CodeGenerator;
import com.reels.common.tenant.TenantContext;
import com.reels.config.AiInfraProperties;
import com.reels.config.WatchProperties;
import com.reels.infrastructure.storage.StorageClient;
import com.reels.infrastructure.storage.StorageClientFactory;
import com.reels.module.ai.entity.AiParseTask;
import com.reels.module.ai.queue.AiTaskEnqueueService;
import com.reels.module.asset.entity.Asset;
import com.reels.module.asset.mapper.AssetWriteMapper;
import com.reels.module.library.entity.Library;
import com.reels.module.library.mapper.LibraryMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * TASK-M1-013 · 目录监听服务(M1-Sprint3 Phase 4)。
 *
 * <p>对一组本地目录做周期性扫描,发现新文件后:</p>
 * <ol>
 *   <li>等待文件大小连续 {@link WatchProperties#getStableWindowSeconds} 秒不变(避免读到半写入的文件)</li>
 *   <li>计算 MD5 → 全局 Set 去重(同一 md5 只入库一次)</li>
 *   <li>上传到 MinIO {@code assets/{yyyy-MM}/{assetCode}.{ext}}</li>
 *   <li>插入 asset 行(sourceType=watch_dir,analysis_status=not_parsed)</li>
 *   <li>入队 **仅 P0** 的 ai_parse_task(M1-022 硬约束:禁止 P1/P2)</li>
 * </ol>
 *
 * <p>默认 {@code reels.watch.enabled=false},只有在
 * {@code application-local.yml} 覆写为 true 时才启动。通过
 * {@link ConditionalOnProperty} 保证默认部署下连 Bean 都不创建。</p>
 *
 * <p><b>为什么走周期扫描而不是 NIO WatchService</b>:</p>
 * <ul>
 *   <li>Windows NIO WatchService 有已知的事件丢失和延迟问题</li>
 *   <li>周期扫描天然配合「大小连续 N 秒不变」稳定窗口判断</li>
 *   <li>简化重试(下一次 scan 自动重试失败项)</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(
        name = "reels.watch.enabled",
        havingValue = "true")
public class DirectoryWatchService {

    private final WatchProperties watchProperties;
    private final AiInfraProperties aiInfraProperties;
    private final StorageClientFactory storageFactory;
    private final LibraryMapper libraryMapper;
    private final AssetWriteMapper assetWriteMapper;
    private final AiTaskEnqueueService aiTaskEnqueueService;

    /** path.toString → 稳定窗口状态(last size + 首次看到该 size 的时间戳)。 */
    private final ConcurrentHashMap<String, StableState> pending = new ConcurrentHashMap<>();
    /** 已处理的 md5 全局集合。简单实现,内存只增不减;生产建议上 Redis SET。 */
    private final Set<String> processedMd5 = ConcurrentHashMap.newKeySet();

    private ScheduledExecutorService scheduler;

    @PostConstruct
    public void start() {
        if (watchProperties.getDirectories() == null || watchProperties.getDirectories().isEmpty()) {
            log.warn("[watch] enabled 但未配置任何目录,不启动线程");
            return;
        }
        log.info("[watch] 启动目录监听线程 · scanIntervalSeconds={} stableWindowSeconds={} directories={}",
                watchProperties.getScanIntervalSeconds(),
                watchProperties.getStableWindowSeconds(),
                watchProperties.getDirectories().size());
        // M1-013 nit(qa→be 2026-04-11):启动时幂等自建 watch 目录,避免 mvn clean 后 scan 线程 WARN spam;
        // 同时把相对路径解析成 absolute 并打 INFO 日志,防止 JVM CWD 漂移(项目根 vs reels-studio-server/ 两种启动方式)。
        for (WatchProperties.Dir d : watchProperties.getDirectories()) {
            Path abs = Path.of(d.getPath()).toAbsolutePath().normalize();
            try {
                Files.createDirectories(abs);
            } catch (Exception e) {
                log.error("[watch] 创建监听目录失败 path={} err={}", abs, e.getMessage(), e);
            }
            log.info("[watch]   watch dir path={} absolute={} org={} workspace={} library={} folder={}",
                    d.getPath(), abs, d.getOrgId(), d.getWorkspaceId(), d.getLibraryId(), d.getFolderId());
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "watch-dir-scanner");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleAtFixedRate(this::safeScan,
                1, watchProperties.getScanIntervalSeconds(), TimeUnit.SECONDS);
    }

    @PreDestroy
    public void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
            log.info("[watch] 停止目录监听");
        }
    }

    private void safeScan() {
        try {
            scan();
        } catch (Throwable t) {
            log.error("[watch] scan cycle failed", t);
        }
    }

    private void scan() {
        for (WatchProperties.Dir cfg : watchProperties.getDirectories()) {
            Path dir = Path.of(cfg.getPath());
            if (!Files.isDirectory(dir)) {
                log.warn("[watch] 目录不存在或不是目录: {}", dir);
                continue;
            }
            try (Stream<Path> files = Files.list(dir)) {
                files.filter(Files::isRegularFile).forEach(f -> tryProcess(f, cfg));
            } catch (Exception e) {
                log.warn("[watch] 列目录失败 path={} err={}", dir, e.getMessage());
            }
        }
    }

    private void tryProcess(Path file, WatchProperties.Dir cfg) {
        long size;
        try {
            size = Files.size(file);
        } catch (Exception e) {
            return; // 文件可能刚被删除
        }
        if (size == 0) return;

        long now = System.currentTimeMillis();
        String key = file.toAbsolutePath().toString();
        StableState state = pending.compute(key, (k, v) -> {
            if (v == null || v.size != size) {
                return new StableState(size, now);  // 第一次看到,或大小变了 → 重新计时
            }
            return v;  // 大小没变 → 保持 firstSeenAt
        });

        long stableFor = now - state.firstSeenAt;
        int stableThreshold = watchProperties.getStableWindowSeconds() * 1000;
        if (stableFor < stableThreshold) return;

        // 稳定了,尝试入库
        try {
            String md5 = computeMd5(file);
            if (!processedMd5.add(md5)) {
                log.info("[watch] 跳过重复文件(md5 去重) file={} md5={}", file.getFileName(), md5);
                pending.remove(key);
                return;
            }
            registerAsset(file, md5, cfg);
            pending.remove(key);
        } catch (Exception e) {
            log.error("[watch] 入库失败 file={} err={}", file, e.getMessage(), e);
            // 失败后保留在 pending,下个 scan cycle 会重试
        }
    }

    /**
     * 把文件上传到 MinIO + 插入 asset 行 + 只入 P0 队列。
     *
     * <p>M1-022 硬约束:**严禁调用 P1/P2 入队**。</p>
     */
    private void registerAsset(Path file, String md5, WatchProperties.Dir cfg) throws Exception {
        // 0. 设置 TenantContext(系统身份,绕过 RBAC)
        TenantContext.set(TenantContext.Ctx.builder()
                .orgId(cfg.getOrgId())
                .workspaceId(cfg.getWorkspaceId())
                .superAdmin(Boolean.TRUE)
                .build());
        try {
            // 1. 自检 library 归属当前租户(TenantSqlInterceptor 会自动追加 org_id/workspace_id)
            Library lib = libraryMapper.findById(cfg.getLibraryId());
            if (lib == null) {
                throw new IllegalStateException("watch library not found or cross tenant: " + cfg.getLibraryId());
            }

            // 2. 生成 asset 编码 + MinIO object key
            String assetCode = generateAssetCode();
            String ext = extractExtension(file.getFileName().toString());
            String yyyyMM = OffsetDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
            String objectKey = String.format("assets/%s/%s%s", yyyyMM, assetCode, ext);

            // 3. 上传到存储(使用当前租户的 default storage policy)
            StorageClient storage = storageFactory.getForCurrentTenant();
            long fileSize = Files.size(file);
            try (InputStream in = Files.newInputStream(file)) {
                storage.put(objectKey, in, fileSize, guessContentType(ext));
            }

            // 4. 插入 asset 行
            Asset asset = new Asset();
            asset.setAssetId(assetCode);
            asset.setOrgId(cfg.getOrgId());
            asset.setWorkspaceId(cfg.getWorkspaceId());
            asset.setLibraryId(cfg.getLibraryId());
            asset.setFolderId(cfg.getFolderId());
            asset.setTitle(stripExtension(file.getFileName().toString()));
            asset.setFileName(file.getFileName().toString());
            asset.setFileMd5(md5);
            asset.setFileSize(fileSize);
            asset.setFormat(stripLeadingDot(ext));
            asset.setStorageUrl(storage.publicUrl(objectKey));
            asset.setSourceType("watch_dir");  // V4 CHECK 枚举
            asset.setAnalysisStatus("not_parsed");  // 调整 4 反转默认
            asset.setReviewStatus("not_analyzed");
            asset.setCreatedBy(cfg.getCreatedBy());
            assetWriteMapper.insert(asset);

            // 5. **只入 P0 队列**(M1-022 硬约束:不得调用 P1/P2 入队)
            //    priority=1 与上传链路 P0 一致,走 stream ai:queue:p1
            AiParseTask task = aiTaskEnqueueService.enqueue(asset.getId(), "P0", 1);

            log.info("[watch] registered asset={} file={} md5={} size={}B task={}",
                    asset.getAssetId(), file.getFileName(), md5, fileSize, task.getTaskId());
        } finally {
            TenantContext.clear();
        }
    }

    private static String computeMd5(Path file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
        }
        byte[] digest = md.digest();
        StringBuilder sb = new StringBuilder(digest.length * 2);
        for (byte b : digest) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private static String generateAssetCode() {
        String ym = OffsetDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
        String rnd = CodeGenerator.next("X").substring(2);
        return "AST-" + ym + "-" + rnd.substring(0, 5);
    }

    private static String extractExtension(String fileName) {
        if (fileName == null) return "";
        int i = fileName.lastIndexOf('.');
        return i < 0 ? "" : fileName.substring(i).toLowerCase(Locale.ROOT);
    }

    private static String stripLeadingDot(String ext) {
        if (ext == null || ext.isEmpty()) return null;
        return ext.startsWith(".") ? ext.substring(1) : ext;
    }

    private static String stripExtension(String fileName) {
        if (fileName == null) return "";
        int i = fileName.lastIndexOf('.');
        return i < 0 ? fileName : fileName.substring(0, i);
    }

    private static String guessContentType(String ext) {
        return switch (ext) {
            case ".mp4", ".m4v" -> "video/mp4";
            case ".mov" -> "video/quicktime";
            case ".mkv" -> "video/x-matroska";
            case ".webm" -> "video/webm";
            case ".avi" -> "video/x-msvideo";
            case ".jpg", ".jpeg" -> "image/jpeg";
            case ".png" -> "image/png";
            default -> "application/octet-stream";
        };
    }

    private record StableState(long size, long firstSeenAt) {}
}
