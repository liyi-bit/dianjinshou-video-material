package com.reels.module.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.reels.common.BusinessException;
import com.reels.common.ErrorCode;
import com.reels.common.tenant.TenantContext;
import com.reels.config.AiInfraProperties;
import com.reels.infrastructure.ffmpeg.FFmpegService;
import com.reels.infrastructure.ffmpeg.FFprobeService;
import com.reels.infrastructure.storage.StorageClient;
import com.reels.infrastructure.storage.StorageClientFactory;
import com.reels.infrastructure.phash.PhashService;
import com.reels.module.ai.entity.AiAnalysisResult;
import com.reels.module.ai.entity.AiParseTask;
import com.reels.module.ai.mapper.AiAnalysisResultMapper;
import com.reels.module.ai.mapper.AiParseTaskMapper;
import com.reels.module.ai.speech.SpeechRecognitionEngine;
import com.reels.module.ai.speech.SpeechResult;
import com.reels.module.ai.speech.SpeechSegment;
import com.reels.module.ai.vision.VisionEngineDescriptor;
import com.reels.module.ai.vision.VisionEngineRegistry;
import com.reels.module.ai.vision.VisionResult;
import com.reels.module.asset.entity.Asset;
import com.reels.module.asset.mapper.AssetWriteMapper;
import com.reels.module.notification.entity.NotificationPayload;
import com.reels.module.notification.service.NotificationProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

/**
 * F3 调整 2 · AI 三级分析管线 · M1-Sprint3 TASK-M1-012(骨架)。
 *
 * <p>不同于旧的 7 步管线,本类按级别分三段独立跑:</p>
 * <ul>
 *   <li>{@link #runP0(String)} —— FFprobe 元数据 + 缩略图 + pHash(纯 CPU,3 秒,默认 0 元)</li>
 *   <li>{@link #runP1(String)} —— P0 基础上加 FFmpeg whisper 滤镜转写 SRT(30 秒,默认 0 元)</li>
 *   <li>{@link #runP2(String)} —— P1 基础上加通义千问 VL 画面理解(3 分钟,≈ 0.5 元/条)</li>
 * </ul>
 *
 * <p>每段独立 {@code @Transactional},失败落 {@code ai_parse_task.errorMessage +
 * finished_at},asset.analysisStatus = "failed";成功写 {@code ai_analysis_result}
 * 行 + asset 对应列 + task markCompleted。</p>
 *
 * <p>M1-012 当前只是**骨架**:真实 MinIO 缩略图/关键帧回传、HTTP VL 调用、Redis Stream
 * 消费在 M1-012 中段完成。骨架已走通编译 + 调用链类型,Worker 会调这三个方法。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiAnalysisPipeline {

    private static final ObjectMapper JSON = new ObjectMapper();

    // M1-012 中段联调 · 2026-04-11 · worker enabled + keyframes 回传 MinIO + analyzing 枚举修复
    private final AiParseTaskMapper taskMapper;
    private final AiAnalysisResultMapper resultMapper;
    private final AssetWriteMapper assetWriteMapper;
    private final AssetMediaFetcher mediaFetcher;
    private final FFprobeService ffprobeService;
    private final FFmpegService ffmpegService;
    private final PhashService phashService;
    private final SpeechRecognitionEngine speechEngine;  // M1-023:接口注入,默认 WhisperLocalEngine
    private final VisionEngineRegistry visionRegistry;   // M2:多引擎策略 · 按 task.engine 分派
    private final AiInfraProperties aiInfraProperties;
    private final StorageClientFactory storageFactory;
    private final NotificationProducer notificationProducer;

    /**
     * P0 快速:元数据 + 缩略图 + pHash。
     *
     * <p><b>不加 @Transactional</b>:同 runCapture——一旦失败,catch 里的 markFailed
     * 会被 Spring 事务回滚,task 永远留在 pending,rescuer 无限重投。
     * 各 mapper call 由 MyBatis 自动 commit,语义独立无须原子。</p>
     *
     * @return 本次写入的 ai_analysis_result 行
     */
    public AiAnalysisResult runP0(String taskId) {
        // BE-003:loadAndMarkRunning 会写 TenantContext,必须在方法体最外层 try/finally 清理,
        // 防止 worker 线程被 Tomcat 复用后下一请求拿到 superAdmin=true 的残留上下文绕过 RBAC。
        try {
        Context ctx = loadAndMarkRunning(taskId);
        try {
            taskMapper.updateProgress(taskId, 10, "正在获取视频文件…");
            Path local = mediaFetcher.fetchToLocal(ctx.asset);

            taskMapper.updateProgress(taskId, 30, "正在分析视频元数据…");
            // 1. FFprobe 元数据
            FFprobeService.ProbeResult probe = ffprobeService.probe(local);

            // 2. 缩略图(取片中点附近,避开开头黑屏)
            Path workDir = Path.of(aiInfraProperties.getFfmpeg().getWorkDir(), "thumbs").toAbsolutePath();
            Path thumbLocal = workDir.resolve(ctx.asset.getAssetId() + ".jpg");
            // 优先取 1/3 处,极短片(<3s)退化到 1s 或 0
            double thumbAt = probe.getDurationSeconds() > 3
                    ? probe.getDurationSeconds() / 3.0
                    : Math.min(1.0, probe.getDurationSeconds() / 2.0);
            ffmpegService.extractThumbnail(local, thumbAt, thumbLocal);

            // 2b. M1-012 中段:thumbLocal upload 回 MinIO 拿公共 URL(assets/thumbs/{assetId}.jpg)
            String thumbnailUrl = uploadThumbnailToMinio(ctx.asset.getAssetId(), thumbLocal);

            taskMapper.updateProgress(taskId, 70, "正在计算感知哈希…");
            // 3. pHash
            String phash = phashService.compute(thumbLocal);

            // 4. 写 ai_analysis_result 行
            AiAnalysisResult row = new AiAnalysisResult();
            row.setAssetId(ctx.asset.getId());
            row.setOrgId(ctx.task.getOrgId());
            row.setWorkspaceId(ctx.task.getWorkspaceId());
            row.setLevel("P0");
            row.setFfprobeMeta(toJsonQuiet(probe));
            row.setThumbnailUrl(thumbnailUrl);
            row.setPhash(phash);
            row.setCostMeta("{\"tokens\":0,\"latency_ms\":0,\"api_cost_cny\":0,\"stage\":\"P0\"}");
            resultMapper.insert(row);

            // 5. 更新 asset 的轻量元数据列
            String resolution = (probe.getWidth() != null && probe.getHeight() != null)
                    ? probe.getWidth() + "x" + probe.getHeight() : null;
            Integer duration = probe.getDurationSeconds() > 0
                    ? (int) Math.round(probe.getDurationSeconds()) : null;
            assetWriteMapper.updateProbeResult(
                    ctx.asset.getId(),
                    duration,
                    probe.getWidth(),
                    probe.getHeight(),
                    resolution,
                    thumbnailUrl,
                    probe.getVideoCodec(),
                    probe.getAudioCodec(),
                    "P0");

            // 6. 任务完成 · P0 不改 analysisStatus(保持 not_parsed,只有 P1/P2 才算"已解析")
            taskMapper.updateProgress(taskId, 100, "元数据解析完成");
            taskMapper.markCompleted(taskId, "P0 done: " + phash);
            log.info("[pipeline/P0] done task={} asset={} phash={} duration={}s",
                    taskId, ctx.asset.getAssetId(), phash, duration);
            return row;
        } catch (BusinessException be) {
            failTask(taskId, be, "P0");
            throw be;
        } catch (Exception e) {
            log.error("[pipeline/P0] unexpected failure task={}", taskId, e);
            String detail = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            failTask(taskId, new BusinessException(ErrorCode.AI_PROCESS_FAILED.code(),
                    truncate(detail, 400)), "P0");
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
        } finally { TenantContext.clear(); }
    }

    /**
     * P1 标准:Whisper 转写 SRT。调用前通常已有 P0(runP0 可单独跑一次,也可由 Worker 串跑)。
     *
     * <p><b>不加 @Transactional</b>:同 runCapture,防止失败时事务回滚吞掉 markFailed。</p>
     */
    public AiAnalysisResult runP1(String taskId) {
        // BE-003:同 runP0,外层 try/finally 兜底清 TenantContext
        try {
        Context ctx = loadAndMarkRunning(taskId);
        try {
            // V28:P1 走独立的 transcript_status 字段，不再触碰 analysis_status
            assetWriteMapper.updateTranscriptStatus(ctx.asset.getId(), "analyzing");
            Path local = mediaFetcher.fetchToLocal(ctx.asset);

            // M1-023:走接口 SpeechRecognitionEngine(默认 WhisperLocalEngine)。
            // M3 切 TencentCloudASREngine 时 Pipeline 一行不改。
            SpeechResult speech = speechEngine.recognize(local);
            String srtText = speech.getSrtText();
            List<SpeechSegment> segments = speech.getSegments();
            String segmentsJson = toJsonQuiet(segments);

            AiAnalysisResult row = new AiAnalysisResult();
            row.setAssetId(ctx.asset.getId());
            row.setOrgId(ctx.task.getOrgId());
            row.setWorkspaceId(ctx.task.getWorkspaceId());
            row.setLevel("P1");
            row.setWhisperSrt(srtText);
            row.setWhisperSegments(segmentsJson);
            row.setCostMeta(speech.getCostMeta());
            resultMapper.insert(row);

            // V28 + Bug 修复(2026-04-14):P1 只写 srt_content + transcript_status,
            // 不再触碰 analysis_level / analysis_status —— 那两个字段专属于 P2 视觉管线。
            // 旧实现盖写 analysis_level='P1' 会导致 P2 视觉数据在详情页被读路径守卫藏起来。
            assetWriteMapper.updateWhisperResult(ctx.asset.getId(), srtText);
            assetWriteMapper.updateTranscriptStatus(ctx.asset.getId(), "done");

            taskMapper.markCompleted(taskId,
                    "P1 done: " + segments.size() + " segments / " + speech.getLatencyMs() + " ms ("
                            + speechEngine.engineName() + ")");
            log.info("[pipeline/P1] done task={} asset={} engine={} segments={} latency={}ms",
                    taskId, ctx.asset.getAssetId(), speechEngine.engineName(),
                    segments.size(), speech.getLatencyMs());
            return row;
        } catch (BusinessException be) {
            failTask(taskId, be, "P1");
            throw be;
        } catch (Exception e) {
            log.error("[pipeline/P1] unexpected failure task={}", taskId, e);
            String detail = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            failTask(taskId, new BusinessException(ErrorCode.AI_PROCESS_FAILED.code(),
                    truncate(detail, 400)), "P1");
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
        } finally { TenantContext.clear(); }
    }

    /**
     * P2 深度:通义千问 VL 关键帧画面理解。
     * 骨架阶段 key 缺失直接走 {@link ErrorCode#DASHSCOPE_KEY_MISSING},task markFailed。
     *
     * <p><b>不加 @Transactional</b>:同 runCapture,防止失败时事务回滚吞掉 markFailed。</p>
     */
    public AiAnalysisResult runP2(String taskId) {
        // BE-003:外层 try/finally 兜底清 TenantContext
        try {
        Context ctx = loadAndMarkRunning(taskId);
        try {
            assetWriteMapper.updateAnalysisStatus(ctx.asset.getId(), "analyzing");

            String engineCode = visionRegistry.resolveEngineCode(ctx.task.getEngine());
            String engineLabel = engineCode;  // 自由模型名称直接作为标签

            boolean urlMode = aiInfraProperties.getVision().isVideoUrlMode();
            VisionResult vl;
            String[] keyframeUrls = new String[0];

            if (urlMode) {
                // URL 模式：生成 presigned URL 直接传给 VL API，跳过本地提帧
                taskMapper.updateProgress(taskId, 20, "正在生成视频访问链接…");
                StorageClient storage = storageFactory.getForTenant(ctx.task.getOrgId(), ctx.task.getWorkspaceId());
                String objectKey = storage.extractKey(ctx.asset.getStorageUrl());
                if (objectKey == null) {
                    throw new BusinessException(ErrorCode.AI_PROCESS_FAILED.code(),
                            "无法从 storageUrl 提取 objectKey，URL 模式需要存储内文件");
                }
                // presigned URL 有效期 1 小时（通义千问 VL API 需要在有效期内访问）
                String presignedUrl = storage.presign(objectKey, 3600);
                checkCancelled(taskId);

                float fps = aiInfraProperties.getVision().getVideoUrlFps();
                taskMapper.updateProgress(taskId, 40, "正在调用 " + engineLabel + " 分析视频…");
                checkCancelled(taskId);
                vl = visionRegistry.analyzeByUrl(engineCode, presignedUrl, fps, null);
            } else {
                // 标准模式：FFmpeg 本地提帧 → base64 → image_url 数组
                taskMapper.updateProgress(taskId, 10, "正在下载视频文件…");
                Path local = mediaFetcher.fetchToLocal(ctx.asset);
                checkCancelled(taskId);  // 检查点 1:下载完成后

                taskMapper.updateProgress(taskId, 30, "正在提取关键帧…");
                // 用 taskId 作子目录，防止同一素材并发 P2 任务互相覆盖关键帧文件
                Path workDir = Path.of(aiInfraProperties.getFfmpeg().getWorkDir(), "keyframes",
                        ctx.asset.getAssetId(), taskId).toAbsolutePath();
                List<Path> keyframes = ffmpegService.extractKeyframes(local, workDir, 5);
                checkCancelled(taskId);  // 检查点 2:关键帧提取后

                taskMapper.updateProgress(taskId, 50, "正在调用 " + engineLabel + " 分析画面…");
                checkCancelled(taskId);  // 检查点 3:调用 VL API 前
                List<String> framesBase64 = framesToBase64(keyframes);
                vl = visionRegistry.analyze(engineCode, framesBase64, null);

                taskMapper.updateProgress(taskId, 80, "正在保存分析结果…");
                keyframeUrls = uploadKeyframesToMinio(ctx.asset.getAssetId(), keyframes);
            }

            taskMapper.updateProgress(taskId, 80, "正在保存分析结果…");

            AiAnalysisResult row = new AiAnalysisResult();
            row.setAssetId(ctx.asset.getId());
            row.setOrgId(ctx.task.getOrgId());
            row.setWorkspaceId(ctx.task.getWorkspaceId());
            row.setLevel("P2");
            row.setKeyframeUrls(keyframeUrls);
            row.setVisionTags(vl.getTags() == null
                    ? new String[0] : vl.getTags().toArray(new String[0]));
            row.setVisionSummary(vl.getSummary());
            // contentJson = AI 输出的结构化 JSON(去掉 API 响应包装)
            // 注意：不能 fallback 到 rawResponse（完整 API 包装体），
            // rawResponse 的顶层 key 是 {id, choices, usage}，前端解析后找不到任何分析字段，
            // 会导致 analysisSections 为空、AI 解析 Tab 空白。
            // AI 返回非 JSON 文本时：visionRaw 存 null，原始文本已通过 visionSummary 保存。
            row.setVisionRaw(vl.getContentJson());
            row.setCostMeta(vl.getCostMeta());
            resultMapper.insert(row);

            assetWriteMapper.updateAnalysisLevel(ctx.asset.getId(), "P2");

            taskMapper.updateProgress(taskId, 100, "解析完成");
            int tagCount = vl.getTags() == null ? 0 : vl.getTags().size();
            taskMapper.markCompleted(taskId, "P2 done: " + tagCount + " tags (" + engineCode + ")");
            log.info("[pipeline/P2] done task={} asset={} engine={} tags={}",
                    taskId, ctx.asset.getAssetId(), engineCode, tagCount);
            return row;
        } catch (InterruptedException ie) {
            log.info("[pipeline/P2] cancelled task={} asset={}", taskId, ctx.asset.getAssetId());
            taskMapper.markCancelled(taskId, ctx.task.getOrgId(), ctx.task.getWorkspaceId());
            assetWriteMapper.updateAnalysisStatus(ctx.asset.getId(), "failed");
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.AI_PROCESS_FAILED.code(), "任务已取消");
        } catch (BusinessException be) {
            failTask(taskId, be, "P2");
            throw be;
        } catch (Exception e) {
            log.error("[pipeline/P2] unexpected failure task={}", taskId, e);
            String detail = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            failTask(taskId, new BusinessException(ErrorCode.AI_PROCESS_FAILED.code(),
                    truncate(detail, 400)), "P2");
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
        } finally { TenantContext.clear(); }
    }

    /**
     * P3.6 · CAPTURE 任务:浏览器插件采集视频的异步拉取 + 探测。
     *
     * <p>跟 {@link #runP0(String)} 几乎一样,差别在于:</p>
     * <ul>
     *   <li>level 是 'CAPTURE' 不是 'P0'(只是任务身份标识)</li>
     *   <li>专门处理"占位 asset 行 + sourceUrl/directUrl 还没有 storage_url"的场景</li>
     *   <li>失败时 markFailed + 把失败原因展开,前端面板能看到完整诊断</li>
     * </ul>
     *
     * <p>fetcher 三条路径(directUrl 直链 / yt-dlp / 直链 GET)任一失败都会被 catch
     * 标 task failed,errorMessage 包含 ErrorCode + 完整异常 message,前端面板可见。</p>
     *
     * <p><b>不能加 @Transactional</b>:Spring 默认对 RuntimeException 回滚,
     * 一旦失败,catch 里的 markFailed 也会被一起回滚,前端永远看不到失败状态。
     * 这里每个 mapper call 由 MyBatis 自动 commit,语义上独立无须原子。</p>
     */
    public AiAnalysisResult runCapture(String taskId) {
        // BE-003:外层 try/finally 兜底清 TenantContext
        try {
        Context ctx = loadAndMarkRunning(taskId);
        try {
            taskMapper.updateProgress(taskId, 10, "正在下载视频文件…");
            Path local = mediaFetcher.fetchToLocal(ctx.asset);

            taskMapper.updateProgress(taskId, 50, "正在分析视频元数据…");
            FFprobeService.ProbeResult probe = ffprobeService.probe(local);

            taskMapper.updateProgress(taskId, 70, "正在生成缩略图…");
            Path workDir = Path.of(aiInfraProperties.getFfmpeg().getWorkDir(), "thumbs").toAbsolutePath();
            Path thumbLocal = workDir.resolve(ctx.asset.getAssetId() + ".jpg");
            double thumbAt = probe.getDurationSeconds() > 3
                    ? probe.getDurationSeconds() / 3.0
                    : Math.min(1.0, probe.getDurationSeconds() / 2.0);
            ffmpegService.extractThumbnail(local, thumbAt, thumbLocal);

            String thumbnailUrl = uploadThumbnailToMinio(ctx.asset.getAssetId(), thumbLocal);
            String phash = phashService.compute(thumbLocal);

            // 写 ai_analysis_result(level=P0,虽然任务 level=CAPTURE,但实际产出物属于 P0 探测)
            AiAnalysisResult row = new AiAnalysisResult();
            row.setAssetId(ctx.asset.getId());
            row.setOrgId(ctx.task.getOrgId());
            row.setWorkspaceId(ctx.task.getWorkspaceId());
            row.setLevel("P0");
            row.setFfprobeMeta(toJsonQuiet(probe));
            row.setThumbnailUrl(thumbnailUrl);
            row.setPhash(phash);
            row.setCostMeta("{\"tokens\":0,\"latency_ms\":0,\"api_cost_cny\":0,\"stage\":\"CAPTURE\"}");
            resultMapper.insert(row);

            // 更新 asset 元数据(此时 storage_url 已由 fetcher 写入)
            String resolution = (probe.getWidth() != null && probe.getHeight() != null)
                    ? probe.getWidth() + "x" + probe.getHeight() : null;
            Integer duration = probe.getDurationSeconds() > 0
                    ? (int) Math.round(probe.getDurationSeconds()) : null;
            assetWriteMapper.updateProbeResult(
                    ctx.asset.getId(), duration, probe.getWidth(), probe.getHeight(),
                    resolution, thumbnailUrl, probe.getVideoCodec(), probe.getAudioCodec(), "P0");

            taskMapper.updateProgress(taskId, 100, "采集完成");
            taskMapper.markCompleted(taskId,
                    "CAPTURE done: " + (duration != null ? duration + "s" : "?") + " · " + phash);
            log.info("[pipeline/CAPTURE] done task={} asset={} phash={} duration={}s",
                    taskId, ctx.asset.getAssetId(), phash, duration);
            return row;
        } catch (BusinessException be) {
            // 详细错误写进 task,前端面板用户可见
            String detail = "[" + be.getCode() + "] " + be.getMessage();
            String urlInfo = ctx.asset.getDirectUrl() != null && !ctx.asset.getDirectUrl().isBlank()
                    ? " · directUrl=" + truncate(ctx.asset.getDirectUrl(), 120)
                    : " · sourceUrl=" + truncate(ctx.asset.getSourceUrl(), 120);
            String full = truncate(detail + urlInfo, 480);
            try {
                taskMapper.markFailed(taskId, full);
            } catch (Exception ignore) {}
            log.warn("[pipeline/CAPTURE] failed task={} asset={} err={}",
                    taskId, ctx.asset.getAssetId(), full);
            throw be;
        } catch (Exception e) {
            log.error("[pipeline/CAPTURE] unexpected failure task={}", taskId, e);
            String full = truncate("[UNKNOWN] " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()), 480);
            try { taskMapper.markFailed(taskId, full); } catch (Exception ignore) {}
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
        } finally { TenantContext.clear(); }
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }

    /**
     * P0 同步版:上传完成后直接在当前线程跑,不依赖 ai_parse_task 行。
     * 失败不阻塞上传(调用方 catch),降级为无缩略图。
     */
    public void runP0Sync(Asset asset) {
        try {
            Path local = mediaFetcher.fetchToLocal(asset);

            // 1. FFprobe 元数据
            FFprobeService.ProbeResult probe = ffprobeService.probe(local);

            // 2. 缩略图
            Path workDir = Path.of(aiInfraProperties.getFfmpeg().getWorkDir(), "thumbs").toAbsolutePath();
            Path thumbLocal = workDir.resolve(asset.getAssetId() + ".jpg");
            double thumbAt = probe.getDurationSeconds() > 3
                    ? probe.getDurationSeconds() / 3.0
                    : Math.min(1.0, probe.getDurationSeconds() / 2.0);
            ffmpegService.extractThumbnail(local, thumbAt, thumbLocal);

            String thumbnailUrl = uploadThumbnailToMinio(asset.getAssetId(), thumbLocal);

            // 3. pHash
            String phash = phashService.compute(thumbLocal);

            // 4. 写 ai_analysis_result 行
            AiAnalysisResult row = new AiAnalysisResult();
            row.setAssetId(asset.getId());
            row.setOrgId(asset.getOrgId());
            row.setWorkspaceId(asset.getWorkspaceId());
            row.setLevel("P0");
            row.setFfprobeMeta(toJsonQuiet(probe));
            row.setThumbnailUrl(thumbnailUrl);
            row.setPhash(phash);
            row.setCostMeta("{\"tokens\":0,\"latency_ms\":0,\"api_cost_cny\":0,\"stage\":\"P0\"}");
            resultMapper.insert(row);

            // 5. 更新 asset 元数据
            String resolution = (probe.getWidth() != null && probe.getHeight() != null)
                    ? probe.getWidth() + "x" + probe.getHeight() : null;
            Integer duration = probe.getDurationSeconds() > 0
                    ? (int) Math.round(probe.getDurationSeconds()) : null;
            assetWriteMapper.updateProbeResult(
                    asset.getId(), duration, probe.getWidth(), probe.getHeight(),
                    resolution, thumbnailUrl, probe.getVideoCodec(), probe.getAudioCodec(), "P0");

            log.info("[pipeline/P0-sync] done asset={} phash={} duration={}s",
                    asset.getAssetId(), phash, duration);
        } catch (Exception e) {
            log.warn("[pipeline/P0-sync] failed asset={} err={} (non-blocking)",
                    asset.getAssetId(), e.getMessage());
        }
    }

    /**
     * 取消检查点:在 Pipeline 耗时步骤之间调用。
     * 检查线程中断标志 + DB 中 task 状态,任一为 cancelled 则抛 InterruptedException。
     */
    public void checkCancelled(String taskId) throws InterruptedException {
        if (Thread.currentThread().isInterrupted()) {
            // 此处在 pipeline run* 方法内调用,TenantContext 已被 loadAndMarkRunning 设置好
            Long orgId = TenantContext.orgId();
            Long wsId = TenantContext.workspaceId();
            if (orgId != null && wsId != null) {
                taskMapper.markCancelled(taskId, orgId, wsId);
            }
            throw new InterruptedException("Task interrupted: " + taskId);
        }
        AiParseTask task = taskMapper.findByTaskId(taskId);
        if (task != null && "cancelled".equals(task.getStatus())) {
            throw new InterruptedException("Task cancelled via DB: " + taskId);
        }
    }

    // ------------------------------------------------------------ helpers

    /**
     * 把 P0 ffmpeg 抽出的缩略图上传到 MinIO,返回前端可访问的公共 URL。
     * key 命名:assets/thumbs/{assetId}.jpg(同 assetId 重传会覆盖,避免脏文件堆积)。
     * 失败不抛异常,记日志并返回本地 file:// 路径作 fallback —— 让 P0 流程能完成,
     * 缩略图缺失只是次要 UX 退化,不应让整个 task 标 failed。
     */
    private String uploadThumbnailToMinio(String assetId, Path thumbLocal) {
        String objectKey = "assets/thumbs/" + assetId + ".jpg";
        StorageClient storage = storageFactory.getForCurrentTenant();
        try (InputStream in = Files.newInputStream(thumbLocal)) {
            long size = Files.size(thumbLocal);
            storage.put(objectKey, in, size, "image/jpeg");
            String url = storage.publicUrl(objectKey);
            log.info("[pipeline/P0] thumbnail uploaded asset={} key={} size={}B url={}",
                    assetId, objectKey, size, url);
            return url;
        } catch (Exception e) {
            log.warn("[pipeline/P0] thumbnail upload failed asset={} key={} err={} (fallback to file://)",
                    assetId, objectKey, e.getMessage());
            return thumbLocal.toUri().toString();
        }
    }

    /**
     * M1-012 中段联调:5 张关键帧 jpg 上传到 MinIO,返回有序 URL 列表。
     * key 命名:{@code assets/keyframes/{assetId}/{idx}.jpg},同 assetId 重上传会覆盖。
     * 单张失败不抛异常,记 warn 降级为 file:// URI,保证 Pipeline 不因单帧上传失败整体 fail。
     */
    private String[] uploadKeyframesToMinio(String assetId, List<Path> keyframes) {
        if (keyframes == null || keyframes.isEmpty()) return new String[0];
        StorageClient storage = storageFactory.getForCurrentTenant();
        String[] urls = new String[keyframes.size()];
        for (int i = 0; i < keyframes.size(); i++) {
            Path p = keyframes.get(i);
            String objectKey = String.format("assets/keyframes/%s/%d.jpg", assetId, i);
            try (InputStream in = Files.newInputStream(p)) {
                long size = Files.size(p);
                storage.put(objectKey, in, size, "image/jpeg");
                urls[i] = storage.publicUrl(objectKey);
                log.info("[pipeline/P2] keyframe uploaded asset={} idx={} key={} size={}B",
                        assetId, i, objectKey, size);
            } catch (Exception e) {
                log.warn("[pipeline/P2] keyframe upload failed asset={} idx={} key={} err={} (fallback file://)",
                        assetId, i, objectKey, e.getMessage());
                urls[i] = p.toUri().toString();
            }
        }
        return urls;
    }

    /**
     * M1-023:关键帧 jpg 路径列表 → base64 字符串列表(不带 data URI 前缀)。
     * 引擎层按协议自行决定是否拼 {@code data:image/jpeg;base64,} 前缀。
     * 读失败的帧被跳过(记 warn 日志),保证 Pipeline 不因单帧损坏而整体 fail。
     */
    private List<String> framesToBase64(List<Path> frames) {
        if (frames == null) return Collections.emptyList();
        List<String> out = new ArrayList<>(frames.size());
        for (Path p : frames) {
            try {
                byte[] bytes = Files.readAllBytes(p);
                out.add(Base64.getEncoder().encodeToString(bytes));
            } catch (Exception e) {
                log.warn("[pipeline] frame base64 encode skip path={} err={}", p, e.getMessage());
            }
        }
        return out;
    }

    private Context loadAndMarkRunning(String taskId) {
        AiParseTask task = taskMapper.findByTaskId(taskId);
        if (task == null) {
            log.warn("[pipeline] task not found: {}", taskId);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
        // 无条件重设 TenantContext：Worker 线程复用时可能带有上个任务的 context，必须覆盖
        TenantContext.set(TenantContext.Ctx.builder()
                .orgId(task.getOrgId())
                .workspaceId(task.getWorkspaceId())
                .superAdmin(Boolean.TRUE) // 系统管线,绕过 RBAC
                .build());
        Asset asset = assetWriteMapper.findForAi(task.getAssetId());
        if (asset == null) {
            log.warn("[pipeline] asset not found: taskId={} assetId={}", taskId, task.getAssetId());
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }
        taskMapper.markRunning(taskId);
        // analysisStatus 不在此处设置,由各级别方法自行决定(P0 不设,P1/P2 设 analyzing)
        return new Context(task, asset);
    }

    private void failTask(String taskId, BusinessException be) {
        failTask(taskId, be, null);
    }

    private void failTask(String taskId, BusinessException be, String level) {
        try {
            taskMapper.markFailed(taskId, "[" + be.getCode() + "] " + be.getMessage());
        } catch (Exception ignore) {
            // 兜底:标记失败本身再挂一次不应把原错误吞掉
        }
        try {
            AiParseTask t = taskMapper.findByTaskId(taskId);
            if (t != null) {
                // V28:P0/未知 不影响状态;P1 失败只翻 transcript_status;P2 失败翻 analysis_status
                if ("P1".equals(level)) {
                    assetWriteMapper.updateTranscriptStatus(t.getAssetId(), "failed");
                } else if ("P2".equals(level)) {
                    assetWriteMapper.updateAnalysisStatus(t.getAssetId(), "failed");
                }
                // P0 / null 不动状态(保持 not_parsed)

                // P1/P2 失败时向素材上传人发送系统通知
                if ("P1".equals(level) || "P2".equals(level)) {
                    sendFailNotification(t, be, level);
                }
            }
        } catch (Exception ignore) {
        }
    }

    private void sendFailNotification(AiParseTask t, BusinessException be, String level) {
        try {
            Asset asset = assetWriteMapper.findForAi(t.getAssetId());
            if (asset == null || asset.getCreatedBy() == null) return;
            String label = "P1".equals(level) ? "AI 转录" : "AI 视觉解析";
            String rawTitle = asset.getTitle() != null ? asset.getTitle() : "未知素材";
            String shortTitle = rawTitle.length() > 20 ? rawTitle.substring(0, 20) + "…" : rawTitle;
            notificationProducer.send(
                    t.getOrgId(), t.getWorkspaceId(), asset.getCreatedBy(),
                    "system",
                    label + "失败：" + shortTitle,
                    be.getMessage(),
                    "/library",
                    null,
                    new NotificationPayload());
        } catch (Exception ignore) {
        }
    }

    private static String toJsonQuiet(Object o) {
        try {
            return JSON.writeValueAsString(o);
        } catch (Exception e) {
            return "{}";
        }
    }

    // 为了避免把无用字段塞进返回的 List
    @SuppressWarnings("unused")
    private static List<String> emptyIfNull(List<String> in) {
        return in == null ? Collections.emptyList() : in;
    }

    private record Context(AiParseTask task, Asset asset) {}
}
