package com.reels.module.asset.upload.service;

import com.reels.common.CodeGenerator;
import com.reels.common.ErrorCode;
import com.reels.common.tenant.TenantContext;
import com.reels.infrastructure.storage.StorageClient;
import com.reels.infrastructure.storage.StorageClientFactory;
import com.reels.infrastructure.storage.StorageObjectNotFoundException;
import com.reels.module.ai.AiAnalysisPipeline;
import com.reels.module.ai.entity.AiParseTask;
import com.reels.module.ai.queue.AiTaskEnqueueService;
import com.reels.module.asset.upload.dto.DuplicateAssetRow;
import com.reels.module.asset.entity.Asset;
import com.reels.module.asset.mapper.AssetWriteMapper;
import com.reels.module.asset.upload.dto.ChunkUploadResponse;
import com.reels.module.asset.upload.dto.CompleteUploadRequest;
import com.reels.module.asset.upload.dto.CompleteUploadResponse;
import com.reels.module.asset.upload.dto.UrlImportRequest;
import com.reels.module.asset.upload.dto.UrlImportResponse;
import com.reels.module.folder.entity.Folder;
import com.reels.module.folder.mapper.FolderMapper;
import com.reels.module.library.entity.Library;
import com.reels.module.library.mapper.LibraryMapper;
import com.reels.module.notification.entity.NotificationPayload;
import com.reels.module.notification.service.NotificationProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class AssetUploadService {

    private final StorageClientFactory storageFactory;
    private final LibraryMapper libraryMapper;
    private final FolderMapper folderMapper;
    private final AssetWriteMapper assetWriteMapper;
    private final AiAnalysisPipeline aiAnalysisPipeline;
    private final AiTaskEnqueueService aiTaskEnqueueService;  // P3.6 capture 任务化
    private final NotificationProducer notificationProducer;  // M1-017

    // ------------------------------------------------------------
    // 1. 分片上传:每片单独 putObject 到 uploads/{uploadId}/{chunkIndex:04d}
    // ------------------------------------------------------------
    public ChunkUploadResponse uploadChunk(MultipartFile file,
                                           int chunkIndex,
                                           int totalChunks,
                                           String uploadId,
                                           Long libraryId) {
        requireWorkspace();
        if (file == null || file.isEmpty()) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        if (uploadId == null || uploadId.isBlank()) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        if (libraryId == null) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        if (chunkIndex < 0 || chunkIndex >= totalChunks) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        // F2:校验 library 归属当前租户(TenantSqlRewriter 自动追加)
        Library lib = libraryMapper.findById(libraryId);
        if (lib == null) {
            throw ErrorCode.LIBRARY_NOT_FOUND.toException();
        }

        String objectKey = chunkKey(uploadId, chunkIndex);
        StorageClient storage = storageFactory.getForCurrentTenant();
        try (InputStream in = file.getInputStream()) {
            storage.put(objectKey, in, file.getSize(), "application/octet-stream");
        } catch (Exception e) {
            log.error("[upload] chunk put failed uploadId={} idx={}", uploadId, chunkIndex, e);
            throw ErrorCode.STORAGE_ERROR.toException();
        }
        log.info("[upload] chunk received uploadId={} idx={}/{} size={}",
                uploadId, chunkIndex, totalChunks, file.getSize());
        return new ChunkUploadResponse(uploadId, chunkIndex, true);
    }

    private static final long S3_MIN_PART_SIZE = 5L * 1024 * 1024; // S3 multipart 最小 part = 5 MiB

    // ------------------------------------------------------------
    // 2. complete:verify → compose → insert asset → enqueue ai_parse_task → clean chunks
    // ------------------------------------------------------------
    @Transactional
    public CompleteUploadResponse complete(CompleteUploadRequest req) {
        requireWorkspace();
        Library lib = libraryMapper.findById(req.getLibraryId());
        if (lib == null) {
            throw ErrorCode.LIBRARY_NOT_FOUND.toException();
        }
        Long folderId = null;
        if (req.getFolderId() != null) {
            Folder f = folderMapper.findById(req.getFolderId());
            if (f == null || !f.getLibraryId().equals(req.getLibraryId())) {
                throw ErrorCode.FOLDER_NOT_FOUND.toException();
            }
            folderId = f.getId();
        }

        // 2.1 校验所有 chunk 存在 + 收集大小
        StorageClient storage = storageFactory.getForCurrentTenant();
        long[] partSizes = new long[req.getTotalChunks()];
        long actualTotal = 0;
        for (int i = 0; i < req.getTotalChunks(); i++) {
            String k = chunkKey(req.getUploadId(), i);
            try {
                partSizes[i] = storage.statSize(k);
                actualTotal += partSizes[i];
            } catch (StorageObjectNotFoundException e) {
                log.warn("[upload] complete: chunk missing uploadId={} idx={}", req.getUploadId(), i);
                throw ErrorCode.UPLOAD_CHUNK_MISSING.toException();
            } catch (Exception e) {
                log.error("[upload] complete: stat chunk error", e);
                throw ErrorCode.STORAGE_ERROR.toException();
            }
        }

        // 2.2 生成 assetId + 目标对象 key,合并
        String assetCode = generateAssetCode();
        String ext = extractExtension(req.getFileName());
        String yyyyMM = OffsetDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
        String finalKey = String.format("assets/%s/%s%s", yyyyMM, assetCode, ext);

        // S3 composeObject 要求每个 source(除最后一片)≥ 5 MiB。
        // 小于该下限时(dev/test 场景)走「顺序流 concat + 单次 putObject」的 fallback。
        boolean canCompose = req.getTotalChunks() == 1
                || allButLastMeetMinSize(partSizes);
        try {
            if (canCompose) {
                List<String> sourceKeys = new ArrayList<>(req.getTotalChunks());
                for (int i = 0; i < req.getTotalChunks(); i++) {
                    sourceKeys.add(chunkKey(req.getUploadId(), i));
                }
                boolean composed = storage.tryCompose(sourceKeys, finalKey);
                if (composed) {
                    log.info("[upload] composeObject ok uploadId={} parts={}",
                            req.getUploadId(), req.getTotalChunks());
                } else {
                    // 存储后端不支持 compose(如 COS),回落到 streamConcat
                    streamConcat(storage, req.getUploadId(), req.getTotalChunks(), actualTotal, finalKey);
                    log.info("[upload] streamConcat ok uploadId={} parts={} total={}",
                            req.getUploadId(), req.getTotalChunks(), actualTotal);
                }
            } else {
                // 分片太小,不能 compose
                streamConcat(storage, req.getUploadId(), req.getTotalChunks(), actualTotal, finalKey);
                log.info("[upload] streamConcat ok uploadId={} parts={} total={}",
                        req.getUploadId(), req.getTotalChunks(), actualTotal);
            }
        } catch (Exception e) {
            log.error("[upload] merge failed uploadId={} canCompose={}", req.getUploadId(), canCompose, e);
            throw ErrorCode.STORAGE_ERROR.toException();
        }

        // 2.3a 重复检测(insert 之前查,避免命中自身)
        DuplicateAssetRow dup = null;
        if (req.getFileMd5() != null && !req.getFileMd5().isBlank()) {
            dup = assetWriteMapper.findByMd5InWorkspace(
                    req.getFileMd5(), TenantContext.workspaceId());
        }

        // 2.3b insert asset 行
        Asset asset = new Asset();
        asset.setAssetId(assetCode);
        asset.setOrgId(TenantContext.orgId());
        asset.setWorkspaceId(TenantContext.workspaceId());
        asset.setLibraryId(req.getLibraryId());
        asset.setFolderId(folderId);
        asset.setTitle(req.getTitle() == null || req.getTitle().isBlank()
                ? stripExtension(req.getFileName()) : req.getTitle());
        asset.setDescription(req.getDescription());
        asset.setFileName(req.getFileName());
        asset.setFileMd5(req.getFileMd5());
        asset.setFileSize(req.getFileSize());
        asset.setFormat(stripLeadingDot(ext));
        asset.setStorageUrl(storage.publicUrl(finalKey));
        asset.setSourceType("upload");
        // D6 + 调整 4(M1-019):上传后默认 not_parsed,用户手动触发 AI 解析才进 pending→analyzing
        asset.setAnalysisStatus("not_parsed");
        // V29 · 四状态互斥:新上传默认进"未标签"桶,用户手动切到 待拉片/已拉片/爆点。
        asset.setReviewStatus("untagged");
        asset.setCreatedBy(TenantContext.userId());
        assetWriteMapper.insert(asset);

        // 2.4 同步跑 P0(ffprobe + 缩略图 + pHash),不走 Redis 队列
        aiAnalysisPipeline.runP0Sync(asset);

        // 2.5 删除 chunk(异步 / 静默失败都可,用同步 best-effort)
        cleanChunks(storage, req.getUploadId(), req.getTotalChunks());

        CompleteUploadResponse resp = new CompleteUploadResponse();
        resp.setAssetId(asset.getAssetId());
        resp.setId(asset.getId());
        resp.setFileName(asset.getFileName());
        resp.setFileSize(asset.getFileSize());
        resp.setStatus("uploaded");
        if (dup != null) {
            CompleteUploadResponse.DuplicateInfo di = new CompleteUploadResponse.DuplicateInfo();
            di.setAssetId(dup.getAssetId());
            di.setId(dup.getId());
            di.setTitle(dup.getTitle());
            di.setLibraryName(dup.getLibraryName());
            di.setFolderPath(dup.getFolderPath());
            di.setFileName(dup.getFileName());
            resp.setDuplicate(di);
            log.info("[upload] duplicate detected asset={} existingAsset={} library={}",
                    asset.getAssetId(), dup.getAssetId(), dup.getLibraryName());
        }
        log.info("[upload] complete asset={} key={}",
                asset.getAssetId(), finalKey);
        return resp;
    }

    // ------------------------------------------------------------
    // 3. URL 导入(A1 兜底):创建占位 asset + 入队,真正下载 M1-Sprint3 capture worker 做
    // ------------------------------------------------------------
    @Transactional
    public UrlImportResponse importFromUrl(UrlImportRequest req) {
        requireWorkspace();
        if (req.getUrl() == null || !req.getUrl().toLowerCase(Locale.ROOT).matches("https?://.+")) {
            throw ErrorCode.URL_INVALID.toException();
        }
        Library lib = libraryMapper.findById(req.getLibraryId());
        if (lib == null) {
            throw ErrorCode.LIBRARY_NOT_FOUND.toException();
        }
        Long folderId = null;
        if (req.getFolderId() != null) {
            Folder f = folderMapper.findById(req.getFolderId());
            if (f == null || !f.getLibraryId().equals(req.getLibraryId())) {
                throw ErrorCode.FOLDER_NOT_FOUND.toException();
            }
            folderId = f.getId();
        }

        String assetCode = generateAssetCode();
        Asset asset = new Asset();
        asset.setAssetId(assetCode);
        asset.setOrgId(TenantContext.orgId());
        asset.setWorkspaceId(TenantContext.workspaceId());
        asset.setLibraryId(req.getLibraryId());
        asset.setFolderId(folderId);
        // 浏览器插件 P3.5:优先用插件传过来的 title / thumbnailUrl(由 main-world hook 抓到)
        String title = (req.getTitle() != null && !req.getTitle().isBlank())
                ? req.getTitle().trim()
                : deriveTitleFromUrl(req.getUrl());
        asset.setTitle(title);
        asset.setFileName(deriveFileNameFromUrl(req.getUrl()));
        asset.setFileSize(0L);
        asset.setSourceType("url");
        asset.setSourceUrl(req.getUrl());
        // 插件抓到的真实直链优先;落库到 mime_type 字段附近的 source_direct_url 字段(没有就先复用 thumbnail_url 是脏方案,
        // 这里直接放 storage_url 反而是错的——P0 还要从 sourceUrl 拉。先放 transient 字段传给 fetcher)
        if (req.getDirectUrl() != null && !req.getDirectUrl().isBlank()) {
            asset.setDirectUrl(req.getDirectUrl().trim());
        }
        if (req.getThumbnailUrl() != null && !req.getThumbnailUrl().isBlank()) {
            asset.setThumbnailUrl(req.getThumbnailUrl().trim());
        }
        // P3.7 · 社交指标 + 作者元数据
        asset.setLikeCount(req.getLikeCount());
        asset.setCommentCount(req.getCommentCount());
        asset.setShareCount(req.getShareCount());
        asset.setFavoriteCount(req.getFavoriteCount());
        asset.setPlayCount(req.getPlayCount());
        if (req.getAuthorName() != null && !req.getAuthorName().isBlank()) {
            asset.setAuthorName(req.getAuthorName().trim());
        }
        if (req.getAuthorId() != null && !req.getAuthorId().isBlank()) {
            asset.setAuthorId(req.getAuthorId().trim());
        }
        if (req.getAuthorAvatarUrl() != null && !req.getAuthorAvatarUrl().isBlank()) {
            asset.setAuthorAvatarUrl(req.getAuthorAvatarUrl().trim());
        }
        asset.setPublishedAt(req.getPublishedAt());
        // D6 + 调整 4(M1-019):URL 导入占位也默认 not_parsed
        asset.setAnalysisStatus("not_parsed");
        // V29 · 四状态互斥:同样默认进"未标签"桶
        asset.setReviewStatus("untagged");
        asset.setCreatedBy(TenantContext.userId());
        assetWriteMapper.insert(asset);

        // P3.6 改造:URL 导入不再同步跑 P0(同步会吞掉失败,前端无感知)。
        // 改为入队一条 CAPTURE 任务,由 AiTaskWorker 异步执行 fetcher + probe,
        // 失败 / 进度 / 取消 都通过 ai_parse_task 行可观测,前端走任务面板查看。
        AiParseTask captureTask = aiTaskEnqueueService.enqueue(
                asset.getId(), "CAPTURE", AiTaskEnqueueService.Trigger.MANUAL_SINGLE);
        log.info("[capture] enqueued capture task={} asset={} url={}",
                captureTask.getTaskId(), asset.getAssetId(), req.getUrl());

        // M1-017 埋点(brainstorming Q4 b · 1 处 · 成功路径 capture 类通知)
        NotificationPayload payload = new NotificationPayload();
        payload.setAssetId(asset.getId());
        payload.setSourceUrl(req.getUrl());
        notificationProducer.send(
                TenantContext.orgId(),
                TenantContext.workspaceId(),
                TenantContext.userId(),
                "capture",
                "URL 导入成功",
                "素材「" + asset.getTitle() + "」已加入素材库",
                "/library/asset/" + asset.getId(),
                null,
                payload);

        UrlImportResponse resp = new UrlImportResponse();
        resp.setAssetId(asset.getAssetId());
        resp.setId(asset.getId());
        resp.setStatus("pending");
        resp.setSourceUrl(req.getUrl());
        resp.setAnalyzeTaskId(captureTask.getTaskId());
        log.info("[capture] url-import placeholder asset={} url={} taskId={}",
                asset.getAssetId(), req.getUrl(), captureTask.getTaskId());
        return resp;
    }

    // ------------------------------------------------------------ helpers

    private static boolean allButLastMeetMinSize(long[] partSizes) {
        for (int i = 0; i < partSizes.length - 1; i++) {
            if (partSizes[i] < S3_MIN_PART_SIZE) return false;
        }
        return true;
    }

    /**
     * Fallback 合并路径:小分片或不支持 compose 的存储(如 COS)，
     * 把所有 chunk 串成一条 InputStream,一次 put 写回。
     */
    private void streamConcat(StorageClient storage, String uploadId, int totalChunks,
                               long totalSize, String finalKey) throws Exception {
        List<InputStream> streams = new ArrayList<>(totalChunks);
        try {
            for (int i = 0; i < totalChunks; i++) {
                streams.add(storage.get(chunkKey(uploadId, i)));
            }
            try (InputStream seq = new SequenceInputStream(Collections.enumeration(streams))) {
                storage.put(finalKey, seq, totalSize, "application/octet-stream");
            }
        } catch (Exception e) {
            for (InputStream s : streams) {
                try { s.close(); } catch (IOException ignore) {}
            }
            throw e;
        }
    }

    private void cleanChunks(StorageClient storage, String uploadId, int totalChunks) {
        for (int i = 0; i < totalChunks; i++) {
            try {
                storage.delete(chunkKey(uploadId, i));
            } catch (Exception e) {
                log.warn("[upload] clean chunk failed uploadId={} idx={} err={}",
                        uploadId, i, e.getMessage());
            }
        }
    }

    private static String chunkKey(String uploadId, int idx) {
        return String.format("uploads/%s/%04d", uploadId, idx);
    }

    private static String generateAssetCode() {
        // AST-YYYY-MM-NNNNN 格式(NNNNN = 随机 5 位大写 hex 简化版)
        String ym = OffsetDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
        String rnd = CodeGenerator.next("X").substring(2); // X-XXXXXXXX → XXXXXXXX
        return "AST-" + ym + "-" + rnd.substring(0, 5);
    }

    private static String extractExtension(String fileName) {
        if (fileName == null) return "";
        int i = fileName.lastIndexOf('.');
        return i < 0 ? "" : fileName.substring(i);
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

    private static String deriveTitleFromUrl(String url) {
        int scheme = url.indexOf("://");
        if (scheme < 0) return url;
        int slash = url.indexOf('/', scheme + 3);
        return slash < 0 ? url : url.substring(scheme + 3, slash);
    }

    private static String deriveFileNameFromUrl(String url) {
        return "[url-import] " + deriveTitleFromUrl(url);
    }

    private static void requireWorkspace() {
        if (TenantContext.orgId() == null || TenantContext.workspaceId() == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
    }
}
