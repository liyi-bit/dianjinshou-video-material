package com.reels.module.breakdown.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reels.common.BusinessException;
import com.reels.common.CodeGenerator;
import com.reels.common.ErrorCode;
import com.reels.common.PageResult;
import com.reels.common.tenant.TenantContext;
import com.reels.config.AiInfraProperties;
import com.reels.infrastructure.ffmpeg.FFmpegService;
import com.reels.infrastructure.ffmpeg.FFprobeService;
import com.reels.module.ai.AssetMediaFetcher;
import com.reels.module.ai.vision.OpenAiCompatibleVisionClient;
import com.reels.module.ai.vision.VisionEngineRegistry;
import com.reels.module.ai.vision.VisionResult;
import com.reels.module.asset.entity.Asset;
import com.reels.module.asset.mapper.AssetMapper;
import com.reels.module.asset.mapper.AssetWriteMapper;
import com.reels.module.asset.service.AssetPresigner;
import com.reels.module.breakdown.dto.HotspotAnalyzeRequest;
import com.reels.module.breakdown.dto.HotspotAnalyzeResponse;
import com.reels.module.breakdown.dto.HotspotTaskListItemVo;
import com.reels.module.breakdown.dto.HotspotTaskListQuery;
import com.reels.module.breakdown.dto.HotspotTaskVo;
import com.reels.module.breakdown.dto.HotspotUpsertRequest;
import com.reels.module.breakdown.dto.HotspotVo;
import com.reels.module.breakdown.entity.BreakdownHotspot;
import com.reels.module.breakdown.entity.BreakdownHotspotTask;
import com.reels.module.breakdown.entity.BreakdownHotspotTaskListRow;
import com.reels.module.breakdown.mapper.BreakdownHotspotMapper;
import com.reels.module.breakdown.mapper.BreakdownHotspotTaskMapper;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * P05 · 拉片工作台 AI 爆点分析服务 + 爆点 CRUD。
 *
 * <p>第一版只实现 AI 爆点分析:抽 N 张等距关键帧 → 走云雾 OpenAI 兼容网关调用
 * Qwen-VL → 把返回的 JSON 拆成 {@link BreakdownHotspot} 行。第二版增加:<br>
 * 1) 按选区 [startMs, endMs] 分析(全片分析仍支持);<br>
 * 2) 状态恢复端点 getActiveOrLatestTask —— 前端刷新页面后能看到 running/failed 态;<br>
 * 3) 手动爆点 CRUD。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BreakdownHotspotService {

    /** 关键帧采样数量。数太少模型判断不准,太多超 token。15 在质量/成本上折中。 */
    private static final int FRAME_COUNT = 15;
    private static final int MIN_FRAME_COUNT = 5;
    private static final long FRAME_BYTES_BUDGET = 600_000L;

    private final ObjectMapper json = new ObjectMapper();
    private final ExecutorService executor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "breakdown-hotspot-worker");
        t.setDaemon(true);
        return t;
    });

    private final AssetMapper assetMapper;
    private final AssetWriteMapper assetWriteMapper;
    private final AssetPresigner assetPresigner;
    private final BreakdownHotspotTaskMapper taskMapper;
    private final BreakdownHotspotMapper hotspotMapper;
    private final AssetMediaFetcher mediaFetcher;
    private final FFprobeService ffprobeService;
    private final FFmpegService ffmpegService;
    private final OpenAiCompatibleVisionClient visionClient;
    private final AiInfraProperties aiInfraProperties;
    private final VisionEngineRegistry visionRegistry;

    // ───────────────────────────────────────── public API

    /** POST /api/v1/breakdown/{assetId}/hotspot-analyze */
    public HotspotAnalyzeResponse startAnalyze(Long assetId, HotspotAnalyzeRequest req) {
        Long hit = assetMapper.findIdInTenant(assetId);
        if (hit == null) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }

        Integer rangeStart = req == null ? null : req.getStartMs();
        Integer rangeEnd = req == null ? null : req.getEndMs();
        boolean keepExisting = req != null && Boolean.TRUE.equals(req.getKeepExisting());
        if (rangeStart != null && rangeEnd != null) {
            if (rangeStart < 0 || rangeEnd <= rangeStart) {
                throw ErrorCode.HOTSPOT_RANGE_INVALID.toException();
            }
        } else if ((rangeStart == null) ^ (rangeEnd == null)) {
            throw ErrorCode.HOTSPOT_RANGE_INVALID.toException();
        }

        String active = taskMapper.findActiveByAssetId(assetId);
        if (active != null) {
            return new HotspotAnalyzeResponse(active, "running");
        }

        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        Long userId = TenantContext.userId();

        BreakdownHotspotTask task = new BreakdownHotspotTask();
        task.setTaskId(CodeGenerator.next("HSP-T"));
        task.setAssetId(assetId);
        task.setOrgId(orgId);
        task.setWorkspaceId(wsId);
        task.setRangeStartMs(rangeStart);
        task.setRangeEndMs(rangeEnd);
        task.setCreatedBy(userId);
        taskMapper.insert(task);

        // 异步执行(独立线程),前端 3s 轮询拿进度
        final String taskId = task.getTaskId();
        final Long finalOrgId = orgId;
        final Long finalWsId = wsId;
        final Long finalUserId = userId;
        final boolean finalKeepExisting = keepExisting;
        executor.submit(() -> runAnalyzeInWorker(taskId, assetId, finalOrgId, finalWsId, finalUserId,
                rangeStart, rangeEnd, finalKeepExisting));

        return new HotspotAnalyzeResponse(taskId, "pending");
    }

    /** GET /api/v1/breakdown/hotspot-tasks/{taskId} */
    public HotspotTaskVo getTask(String taskId) {
        BreakdownHotspotTask task = taskMapper.findByTaskId(taskId);
        if (task == null) {
            throw ErrorCode.AI_PARSE_TASK_NOT_FOUND.toException();
        }
        return toTaskVo(task);
    }

    /**
     * GET /api/v1/breakdown/{assetId}/hotspot-task/active
     *
     * <p>状态恢复端点:优先返回活跃任务(pending/running),没有则返回最近的 terminal 任务
     * (completed/failed),让刷新页面后仍能看到失败/成功态。找不到任何任务时返回 null。</p>
     */
    public HotspotTaskVo getActiveOrLatestTask(Long assetId) {
        Long hit = assetMapper.findIdInTenant(assetId);
        if (hit == null) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }
        BreakdownHotspotTask task = taskMapper.findLatestByAssetId(assetId);
        return task == null ? null : toTaskVo(task);
    }

    /** V28 · GET /api/v1/breakdown/hotspot-tasks · 任务中心列表 */
    public PageResult<HotspotTaskListItemVo> listTasks(HotspotTaskListQuery q) {
        int page = (q.getPage() == null || q.getPage() < 1) ? 1 : q.getPage();
        int size = (q.getPageSize() == null || q.getPageSize() < 1) ? 20 : Math.min(q.getPageSize(), 50);
        int offset = (page - 1) * size;

        List<String> statuses = parseStatuses(q.getStatus());
        List<BreakdownHotspotTaskListRow> rows = taskMapper.listByWorkspace(statuses, offset, size);
        long total = taskMapper.countByWorkspace(statuses);

        List<HotspotTaskListItemVo> items = new ArrayList<>(rows.size());
        for (BreakdownHotspotTaskListRow row : rows) {
            HotspotTaskListItemVo vo = new HotspotTaskListItemVo();
            vo.setTaskId(row.getTaskId());
            vo.setAssetId(row.getAssetId());
            vo.setAssetName(row.getAssetName());
            vo.setThumbnailUrl(assetPresigner.buildThumbnailUrl(row.getAssetThumbnailUrl()));
            vo.setFormat(row.getFormat());
            vo.setDuration(row.getDuration());
            vo.setResolution(row.getResolution());
            vo.setFileSize(row.getFileSize());
            vo.setStatus(row.getStatus());
            vo.setProgress(row.getProgress());
            vo.setProgressMessage(row.getProgressMessage());
            vo.setErrorMessage(row.getErrorMessage());
            vo.setRangeStartMs(row.getRangeStartMs());
            vo.setRangeEndMs(row.getRangeEndMs());
            vo.setStartedAt(row.getStartedAt());
            vo.setFinishedAt(row.getFinishedAt());
            vo.setCreatedAt(row.getCreatedAt());
            items.add(vo);
        }
        return PageResult.of(items, total, page, size);
    }

    /** V28 · DELETE /api/v1/breakdown/hotspot-tasks/{taskId} · 删除任务记录(running 不允许) */
    public void deleteTask(String taskId) {
        BreakdownHotspotTask task = taskMapper.findByTaskId(taskId);
        if (task == null) {
            throw ErrorCode.AI_PARSE_TASK_NOT_FOUND.toException();
        }
        if ("running".equals(task.getStatus())) {
            throw ErrorCode.AI_PARSE_TASK_NOT_DELETABLE.toException();
        }
        taskMapper.deleteByTaskId(taskId);
    }

    /** 一键清除已结束的爆款任务(completed / cancelled / failed)。running 的不会被清掉。 */
    public int clearFinishedTasks() {
        int deleted = taskMapper.deleteFinished();
        log.info("[breakdown] cleared finished hotspot tasks count={}", deleted);
        return deleted;
    }

    private static List<String> parseStatuses(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of("pending", "running", "failed");
        }
        if ("all".equalsIgnoreCase(raw.trim())) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String s : raw.split(",")) {
            String t = s.trim().toLowerCase();
            if (t.isEmpty()) continue;
            if (t.equals("pending") || t.equals("running") || t.equals("completed") || t.equals("failed")) {
                out.add(t);
            }
        }
        return out;
    }

    /** GET /api/v1/breakdown/{assetId}/hotspots */
    public List<HotspotVo> listHotspots(Long assetId) {
        Long hit = assetMapper.findIdInTenant(assetId);
        if (hit == null) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }
        List<BreakdownHotspot> rows = hotspotMapper.listByAssetId(assetId);
        List<HotspotVo> list = new ArrayList<>(rows.size());
        for (BreakdownHotspot r : rows) list.add(toHotspotVo(r));
        return list;
    }

    private List<Path> fitFramesToBudget(List<Path> frames) {
        if (frames == null || frames.isEmpty()) return List.of();
        long bytes = totalFrameBytes(frames);
        if (bytes <= FRAME_BYTES_BUDGET || frames.size() <= MIN_FRAME_COUNT) {
            return frames;
        }

        List<Path> selected = frames;
        int targetCount = frames.size();
        while (targetCount > MIN_FRAME_COUNT && totalFrameBytes(selected) > FRAME_BYTES_BUDGET) {
            targetCount--;
            selected = pickEvenly(frames, targetCount);
        }
        log.info("[breakdown/hotspot] trimmed vision frames {} -> {}, bytes {} -> {} (budget={})",
                frames.size(), selected.size(), bytes, totalFrameBytes(selected), FRAME_BYTES_BUDGET);
        return selected;
    }

    private static List<Path> pickEvenly(List<Path> frames, int targetCount) {
        if (targetCount >= frames.size()) return frames;
        if (targetCount <= 0) return List.of();
        if (targetCount == 1) return List.of(frames.get(frames.size() / 2));

        List<Path> out = new ArrayList<>(targetCount);
        int lastIndex = frames.size() - 1;
        for (int i = 0; i < targetCount; i++) {
            int index = (int) Math.round(i * (double) lastIndex / (targetCount - 1));
            Path p = frames.get(index);
            if (out.isEmpty() || !out.get(out.size() - 1).equals(p)) {
                out.add(p);
            }
        }
        return out;
    }

    private static long totalFrameBytes(List<Path> frames) {
        long total = 0;
        for (Path frame : frames) {
            try {
                total += Files.size(frame);
            } catch (Exception ignore) {
                // Missing frames are skipped when converted to base64.
            }
        }
        return total;
    }

    /** POST /api/v1/breakdown/{assetId}/hotspots · 创建手动爆点 */
    public HotspotVo createManual(Long assetId, HotspotUpsertRequest req) {
        Long hit = assetMapper.findIdInTenant(assetId);
        if (hit == null) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }
        if (req.getStartMs() == null || req.getEndMs() == null || req.getEndMs() <= req.getStartMs()) {
            throw ErrorCode.HOTSPOT_RANGE_INVALID.toException();
        }

        BreakdownHotspot row = new BreakdownHotspot();
        row.setHotspotId(CodeGenerator.next("HSP"));
        row.setAssetId(assetId);
        row.setOrgId(TenantContext.orgId());
        row.setWorkspaceId(TenantContext.workspaceId());
        row.setStartMs(req.getStartMs());
        row.setEndMs(req.getEndMs());
        row.setTitle(truncate(req.getTitle(), 200));
        row.setCategory(truncate(req.getCategory(), 32));
        row.setProductDisplay(req.getProductDisplay());
        row.setKeyElements(req.getKeyElements());
        row.setContentStrategy(req.getContentStrategy());
        row.setProductionSkill(req.getProductionSkill());
        row.setHotspotRelation(req.getHotspotRelation());
        row.setTags(req.getTags() == null ? new String[0] : req.getTags());
        row.setScore(req.getScore());
        row.setSource("manual");
        row.setTaskId(null);
        row.setCreatedBy(TenantContext.userId());
        hotspotMapper.insert(row);

        BreakdownHotspot saved = hotspotMapper.findByHotspotId(row.getHotspotId());
        return toHotspotVo(saved);
    }

    /** PATCH /api/v1/breakdown/hotspots/{hotspotId} · 编辑任一字段 */
    public HotspotVo update(String hotspotId, HotspotUpsertRequest req) {
        BreakdownHotspot existing = hotspotMapper.findByHotspotId(hotspotId);
        if (existing == null) {
            throw ErrorCode.HOTSPOT_NOT_FOUND.toException();
        }
        Integer startMs = req.getStartMs();
        Integer endMs = req.getEndMs();
        int effectiveStart = startMs == null ? existing.getStartMs() : startMs;
        int effectiveEnd = endMs == null ? existing.getEndMs() : endMs;
        if (effectiveEnd <= effectiveStart || effectiveStart < 0) {
            throw ErrorCode.HOTSPOT_RANGE_INVALID.toException();
        }
        hotspotMapper.updateById(
                hotspotId,
                startMs, endMs,
                truncate(req.getTitle(), 200),
                truncate(req.getCategory(), 32),
                req.getProductDisplay(),
                req.getKeyElements(),
                req.getContentStrategy(),
                req.getProductionSkill(),
                req.getHotspotRelation(),
                req.getTags(),
                req.getScore()
        );
        return toHotspotVo(hotspotMapper.findByHotspotId(hotspotId));
    }

    /** DELETE /api/v1/breakdown/hotspots/{hotspotId} */
    public void delete(String hotspotId) {
        BreakdownHotspot existing = hotspotMapper.findByHotspotId(hotspotId);
        if (existing == null) {
            throw ErrorCode.HOTSPOT_NOT_FOUND.toException();
        }
        hotspotMapper.deleteByHotspotId(hotspotId);
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    // ───────────────────────────────────────── worker

    private void runAnalyzeInWorker(String taskId, Long assetId, Long orgId, Long wsId, Long userId,
                                    Integer rangeStartMs, Integer rangeEndMs, boolean keepExisting) {
        // 独立线程必须手动铺租户上下文,后续 Mapper 的 @TenantScoped 才能注入条件。
        TenantContext.set(TenantContext.Ctx.builder()
                .orgId(orgId)
                .workspaceId(wsId)
                .userId(userId)
                .superAdmin(Boolean.TRUE)
                .build());
        try {
            taskMapper.markRunning(taskId, 5, "准备视频文件…");
            Asset asset = assetWriteMapper.findForAi(assetId);
            if (asset == null) {
                taskMapper.markFailed(taskId, "素材不存在");
                return;
            }

            taskMapper.updateProgress(taskId, 15, "正在下载视频…");
            Path local = mediaFetcher.fetchToLocal(asset);

            taskMapper.updateProgress(taskId, 30, "正在分析视频时长…");
            FFprobeService.ProbeResult probe = ffprobeService.probe(local);
            double durationSec = probe.getDurationSeconds();
            if (durationSec <= 0.5) {
                taskMapper.markFailed(taskId, "视频时长异常,无法进行爆点分析");
                return;
            }

            // 计算实际抽帧区间(秒)
            double startSec = 0.0;
            double endSec = durationSec;
            if (rangeStartMs != null && rangeEndMs != null) {
                startSec = Math.max(0.0, rangeStartMs / 1000.0);
                endSec = Math.min(durationSec, rangeEndMs / 1000.0);
                if (endSec - startSec < 0.5) {
                    taskMapper.markFailed(taskId, "选区过短,无法进行爆点分析");
                    return;
                }
            }
            double windowSec = endSec - startSec;

            String frameMsg = "正在抽取 " + FRAME_COUNT + " 张关键帧…"
                    + (rangeStartMs != null ? String.format("(选区 %.1fs-%.1fs)", startSec, endSec) : "");
            taskMapper.updateProgress(taskId, 45, frameMsg);
            List<Path> frames = extractEvenlySpacedFrames(asset.getAssetId(), local, startSec, endSec, FRAME_COUNT);
            if (frames.isEmpty()) {
                taskMapper.markFailed(taskId, "抽取关键帧失败");
                return;
            }

            taskMapper.updateProgress(taskId, 60, "正在调用 AI 模型分析爆点…");
            frames = fitFramesToBudget(frames);
            List<String> framesBase64 = framesToBase64(frames);
            long frameBytes = totalFrameBytes(frames);
            long frameBase64Chars = framesBase64.stream().mapToLong(String::length).sum();
            log.info("[breakdown/hotspot] vision payload frames={} frameBytes={} base64Chars={}",
                    frames.size(), frameBytes, frameBase64Chars);
            long frameGapMs = (long) Math.round(windowSec * 1000.0 / frames.size());
            String prompt = HotspotPrompt.build(windowSec, frames.size(), frameGapMs);

            AiInfraProperties.Yunwu yw = aiInfraProperties.getYunwu();
            String model = visionRegistry.resolveEngineCode(null);
            String apiKey = visionRegistry.resolveApiKey();

            VisionResult vr = visionClient.analyze(yw.getBaseUrl(), apiKey, model, framesBase64, prompt);

            taskMapper.updateProgress(taskId, 85, "正在解析爆点结果…");
            String contentJson = vr.getContentJson();
            if (contentJson == null || contentJson.isBlank()) {
                contentJson = vr.getSummary();
            }
            // 全片 totalMs 用于 clamp;模型返回的是相对 startSec 的时间,这里要加回去
            int totalMs = (int) Math.round(durationSec * 1000);
            int offsetMs = (int) Math.round(startSec * 1000);
            int inserted = parseAndPersist(contentJson, taskId, assetId, orgId, wsId, userId,
                    totalMs, offsetMs, rangeStartMs, rangeEndMs, keepExisting);
            if (inserted == 0) {
                taskMapper.markFailed(taskId, "模型未返回任何有效爆点,请稍后重试");
                return;
            }

            taskMapper.markCompleted(taskId, "分析完成,共 " + inserted + " 个爆点");
            log.info("[breakdown/hotspot] done task={} asset={} hotspots={}", taskId, assetId, inserted);
        } catch (BusinessException be) {
            log.warn("[breakdown/hotspot] business failure task={} code={} msg={}",
                    taskId, be.getCode(), be.getMessage());
            safelyMarkFailed(taskId, "[" + be.getCode() + "] " + be.getMessage());
        } catch (Exception e) {
            log.error("[breakdown/hotspot] unexpected failure task={}", taskId, e);
            safelyMarkFailed(taskId, "内部错误:" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        } finally {
            TenantContext.clear();
        }
    }

    private void safelyMarkFailed(String taskId, String msg) {
        try {
            taskMapper.markFailed(taskId, truncate(msg, 480));
        } catch (Exception ignore) {
        }
    }

    // ───────────────────────────────────────── frame extraction

    private List<Path> extractEvenlySpacedFrames(String assetCode, Path input,
                                                 double startSec, double endSec, int count) {
        Path workDir = Path.of(aiInfraProperties.getFfmpeg().getWorkDir(), "hotspot-frames", assetCode)
                .toAbsolutePath();
        try {
            Files.createDirectories(workDir);
        } catch (Exception e) {
            log.warn("[breakdown/hotspot] mkdir failed {}: {}", workDir, e.getMessage());
            return List.of();
        }

        double windowSec = Math.max(0.1, endSec - startSec);
        List<Path> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            // 落在每一段中点,避开 0 秒黑屏和末尾淡出
            double frac = (i + 0.5) / count;
            double at = Math.max(startSec + 0.05, Math.min(endSec - 0.05, startSec + frac * windowSec));
            Path target = workDir.resolve("frame-" + i + ".jpg");
            try {
                ffmpegService.extractThumbnail(input, at, target);
                if (Files.exists(target) && Files.size(target) > 0) {
                    out.add(target);
                }
            } catch (Exception e) {
                log.warn("[breakdown/hotspot] extract frame fail i={} at={}s: {}",
                        i, at, e.getMessage());
            }
        }
        return out;
    }

    private List<String> framesToBase64(List<Path> frames) {
        List<String> list = new ArrayList<>(frames.size());
        for (Path p : frames) {
            try {
                byte[] bytes = Files.readAllBytes(p);
                list.add(Base64.getEncoder().encodeToString(bytes));
            } catch (Exception e) {
                log.warn("[breakdown/hotspot] read frame fail {}: {}", p, e.getMessage());
            }
        }
        return list;
    }

    // ───────────────────────────────────────── JSON parsing

    private int parseAndPersist(String contentText,
                                String taskId,
                                Long assetId,
                                Long orgId,
                                Long wsId,
                                Long createdBy,
                                int totalMs,
                                int offsetMs,
                                Integer rangeStartMs,
                                Integer rangeEndMs,
                                boolean keepExisting) {
        if (contentText == null || contentText.isBlank()) return 0;
        // 模型有时返回 Unicode 弯引号（" " ' '），PostgreSQL/Jackson 无法解析为合法 JSON
        String cleaned = stripFence(contentText)
                .replace('\u201C', '"').replace('\u201D', '"')  // " " → "
                .replace('\u2018', '\'').replace('\u2019', '\''); // ' ' → '

        JsonNode root;
        try {
            root = json.readTree(cleaned);
        } catch (Exception e) {
            // 兜底 1:LLM 经常在 string value 里塞未转义的双引号(引用台词/强调),
            // 用状态机扫描后转义,90% 这类失败都能救回来。
            String repaired = repairUnescapedQuotes(cleaned);
            try {
                root = json.readTree(repaired);
                log.info("[breakdown/hotspot] json repaired by quote-escaper, original len={} repaired len={}",
                        cleaned.length(), repaired.length());
            } catch (Exception eRepair) {
                // 兜底 2:截断到第一个 { 与最后一个 } 之间,处理模型在前后加了多余文本的情况
                int lo = cleaned.indexOf('{');
                int hi = cleaned.lastIndexOf('}');
                if (lo >= 0 && hi > lo) {
                    String braced = repairUnescapedQuotes(cleaned.substring(lo, hi + 1));
                    try {
                        root = json.readTree(braced);
                        log.info("[breakdown/hotspot] json repaired by brace+quote-escaper");
                    } catch (Exception e2) {
                        log.warn("[breakdown/hotspot] json parse failed: {} | rawLen={} content={}",
                                e2.getMessage(), cleaned.length(),
                                cleaned.length() > 800 ? cleaned.substring(0, 800) + "…" : cleaned);
                        return 0;
                    }
                } else {
                    log.warn("[breakdown/hotspot] content not json | rawLen={} content={}",
                            cleaned.length(),
                            cleaned.length() > 800 ? cleaned.substring(0, 800) + "…" : cleaned);
                    return 0;
                }
            }
        }

        JsonNode arr = root.path("hotspots");
        if (!arr.isArray() || arr.isEmpty()) return 0;

        // 幂等:重跑前清掉该范围内的旧 AI 爆点(全片分析时清全部 AI 爆点)。
        // keepExisting=true 时跳过清理,新爆点直接追加。
        if (!keepExisting) {
            hotspotMapper.deleteAiByAssetId(assetId, rangeStartMs, rangeEndMs);
        }

        int ok = 0;
        for (JsonNode node : arr) {
            try {
                int startMs = clampMs(node.path("startMs").asInt(0) + offsetMs, totalMs);
                int endMs = clampMs(node.path("endMs").asInt(startMs + 1000) + offsetMs, totalMs);
                if (endMs <= startMs) endMs = Math.min(totalMs, startMs + 1000);

                BreakdownHotspot row = new BreakdownHotspot();
                row.setHotspotId(CodeGenerator.next("HSP"));
                row.setAssetId(assetId);
                row.setOrgId(orgId);
                row.setWorkspaceId(wsId);
                row.setStartMs(startMs);
                row.setEndMs(endMs);
                row.setTitle(truncate(node.path("title").asText(""), 200));
                row.setCategory(truncate(node.path("category").asText(""), 32));
                row.setProductDisplay(node.path("productDisplay").asText(""));
                row.setKeyElements(node.path("keyElements").asText(""));
                row.setContentStrategy(node.path("contentStrategy").asText(""));
                row.setProductionSkill(node.path("productionSkill").asText(""));
                row.setHotspotRelation(node.path("hotspotRelation").asText(""));
                row.setTags(readTags(node.path("tags")));
                row.setScore(node.path("score").isNumber() ? node.path("score").asInt() : null);
                row.setSource("ai");
                row.setTaskId(taskId);
                row.setCreatedBy(createdBy);
                hotspotMapper.insert(row);
                ok++;
            } catch (Exception e) {
                log.warn("[breakdown/hotspot] skip bad hotspot: {}", e.getMessage());
            }
        }
        return ok;
    }

    private static String[] readTags(JsonNode node) {
        if (!node.isArray()) return new String[0];
        List<String> tags = new ArrayList<>(node.size());
        for (JsonNode t : node) {
            String s = t.asText("").trim();
            if (!s.isEmpty()) tags.add(s);
        }
        return tags.toArray(new String[0]);
    }

    private static int clampMs(int v, int max) {
        if (v < 0) return 0;
        if (v > max) return max;
        return v;
    }

    private static String stripFence(String text) {
        String t = text.trim();
        if (t.startsWith("```")) {
            int firstNl = t.indexOf('\n');
            int lastFence = t.lastIndexOf("```");
            if (firstNl > 0 && lastFence > firstNl) {
                return t.substring(firstNl + 1, lastFence).trim();
            }
        }
        return t;
    }

    /**
     * 修复 LLM 常见 JSON 错误:在 string value 内部塞了未转义的双引号(用于引用台词/强调)。
     * 状态机扫一遍,在 string 内遇到 " 时,看后面紧跟的非空白字符:
     *   - 是 , } ] : 之一 → 合法关闭,退出 string
     *   - 否则 → 这个 " 是嵌入的,转义为 \"
     */
    private static String repairUnescapedQuotes(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 32);
        boolean inString = false;
        boolean escaped = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (escaped) {
                sb.append(c);
                escaped = false;
                continue;
            }
            if (c == '\\') {
                sb.append(c);
                escaped = true;
                continue;
            }
            if (c == '"') {
                if (!inString) {
                    inString = true;
                    sb.append(c);
                } else {
                    int j = i + 1;
                    while (j < s.length() && Character.isWhitespace(s.charAt(j))) j++;
                    char next = j < s.length() ? s.charAt(j) : '\0';
                    if (next == ',' || next == '}' || next == ']' || next == ':' || next == '\0') {
                        inString = false;
                        sb.append(c);
                    } else {
                        sb.append("\\\"");
                    }
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    // ───────────────────────────────────────── VO mapping

    private static HotspotTaskVo toTaskVo(BreakdownHotspotTask task) {
        HotspotTaskVo vo = new HotspotTaskVo();
        vo.setTaskId(task.getTaskId());
        vo.setAssetId(task.getAssetId());
        vo.setStatus(task.getStatus());
        vo.setProgress(task.getProgress() == null ? 0 : task.getProgress());
        vo.setProgressMessage(task.getProgressMessage());
        vo.setErrorMessage(task.getErrorMessage());
        vo.setRangeStartMs(task.getRangeStartMs());
        vo.setRangeEndMs(task.getRangeEndMs());
        vo.setStartedAt(task.getStartedAt());
        vo.setFinishedAt(task.getFinishedAt());
        vo.setCreatedAt(task.getCreatedAt());
        return vo;
    }

    private static HotspotVo toHotspotVo(BreakdownHotspot row) {
        HotspotVo vo = new HotspotVo();
        vo.setHotspotId(row.getHotspotId());
        vo.setAssetId(row.getAssetId());
        vo.setStartMs(row.getStartMs());
        vo.setEndMs(row.getEndMs());
        vo.setTitle(row.getTitle());
        vo.setCategory(row.getCategory());
        vo.setProductDisplay(row.getProductDisplay());
        vo.setKeyElements(row.getKeyElements());
        vo.setContentStrategy(row.getContentStrategy());
        vo.setProductionSkill(row.getProductionSkill());
        vo.setHotspotRelation(row.getHotspotRelation());
        vo.setTags(row.getTags() == null ? new String[0] : row.getTags());
        vo.setScore(row.getScore());
        vo.setSource(row.getSource());
        return vo;
    }
}
