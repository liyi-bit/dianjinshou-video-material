package com.reels.module.ai.service;

import com.reels.common.ErrorCode;
import com.reels.common.PageResult;
import com.reels.common.tenant.TenantContext;
import com.reels.module.ai.dto.AiParseBatchResponse;
import com.reels.module.ai.dto.AiParseSingleResponse;
import com.reels.module.ai.dto.AiParseTaskListItemDTO;
import com.reels.module.ai.dto.AiParseTaskListQuery;
import com.reels.module.ai.entity.AiParseTask;
import com.reels.module.ai.entity.AiParseTaskListRow;
import com.reels.module.ai.mapper.AiParseTaskMapper;
import com.reels.module.ai.queue.AiTaskEnqueueService;
import com.reels.module.ai.queue.AiTaskWorker;
import com.reels.module.ai.vision.VisionEngineRegistry;
import com.reels.module.asset.mapper.AssetMapper;
import com.reels.module.asset.mapper.AssetWriteMapper;
import com.reels.module.asset.service.AssetPresigner;
import com.reels.module.settings.service.AiModelSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * M1-019 · 调整 4 · 用户手动触发 AI 解析(P1 / P2)。
 *
 * <p>两个入口:</p>
 * <ul>
 *   <li>{@link #triggerSingle}:单条手动。对租户存在性 → 404005 / 已有 running 任务 → 400005</li>
 *   <li>{@link #triggerBatch}:批量手动。跨租户 / 不存在的 id 被过滤,返回 skipped 计数;不对 running 做硬拦截</li>
 * </ul>
 *
 * <p>入队走 {@link AiTaskEnqueueService.Trigger#MANUAL_SINGLE}(priority=1)
 * / {@link AiTaskEnqueueService.Trigger#MANUAL_BATCH}(priority=3),
 * 4 路 Stream 的 p1 / p3 槽位。Worker 按数字优先级顺序消费。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiParseService {

    private static final Set<String> VALID_STATUSES = Set.of(
            "pending", "running", "completed", "failed", "cancelled");
    private static final List<String> DEFAULT_LIST_STATUSES = List.of("pending", "running", "failed");
    private static final Set<String> VALID_LEVELS = Set.of(
            "P0", "P1", "P2", "P3", "CAPTURE", "SCRIPT_GEN");

    private final AssetMapper assetMapper;
    private final AssetWriteMapper assetWriteMapper;
    private final AiParseTaskMapper aiParseTaskMapper;
    private final AiTaskEnqueueService aiTaskEnqueueService;
    private final AiTaskWorker aiTaskWorker;
    private final AssetPresigner assetPresigner;
    private final VisionEngineRegistry visionEngineRegistry;
    private final AiModelSettingsService aiModelSettingsService;

    @Transactional
    public AiParseSingleResponse triggerSingle(Long assetId, String rawLevel, String rawEngine) {
        String level = normalizeLevel(rawLevel);
        String engineCode = resolveEngineWithWorkspaceOverride(rawEngine);

        // 1. 租户存在性(TenantSqlInterceptor 自动追加 org_id/workspace_id)
        Long hit = assetMapper.findIdInTenant(assetId);
        if (hit == null) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }

        // 2. 幂等守:同 asset + 同 level 不能重复排队；P1/P2 互相独立，可同时进队列
        int active = aiParseTaskMapper.countActiveByAssetIdAndLevel(assetId, level);
        if (active > 0) {
            throw ErrorCode.AI_PARSE_BUSY.toException();
        }

        // 3. 入队(MANUAL_SINGLE priority=1,走 Stream ai:queue:p1)
        AiParseTask task = aiTaskEnqueueService.enqueue(
                assetId, level, AiTaskEnqueueService.Trigger.MANUAL_SINGLE, engineCode);

        // 4. 立即把状态推进到 pending,前端可即刻渲染进行中状态,不必等 Worker 消费。
        //    P1(口播稿) 只动 transcript_status;P2(视觉解析) 只动 analysis_status。两条流水线独立。
        if ("P1".equals(level)) {
            assetWriteMapper.updateTranscriptStatus(assetId, "pending");
        } else {
            assetWriteMapper.updateAnalysisStatus(assetId, "pending");
        }

        log.info("[ai-parse] single asset={} level={} engine={} task={}",
                assetId, level, engineCode, task.getTaskId());
        return new AiParseSingleResponse(task.getTaskId(), level, task.getStatus());
    }

    @Transactional
    public AiParseBatchResponse triggerBatch(List<Long> assetIds, String rawLevel, String rawEngine) {
        if (assetIds == null || assetIds.isEmpty()) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        String level = normalizeLevel(rawLevel);
        String engineCode = resolveEngineWithWorkspaceOverride(rawEngine);

        // 1. 去重
        List<Long> uniqIds = new ArrayList<>(new HashSet<>(assetIds));
        int total = uniqIds.size();

        // 2. 租户过滤(跨租户 / 不存在的 id 直接丢弃)
        List<Long> inTenant = assetMapper.findIdsInTenant(uniqIds);
        if (inTenant == null) inTenant = Collections.emptyList();
        Set<Long> inTenantSet = new HashSet<>(inTenant);

        // 3. 保持请求顺序入队可过滤出的 id
        List<String> taskIds = new ArrayList<>();
        List<Long> queuedIds = new ArrayList<>();
        for (Long id : uniqIds) {
            if (!inTenantSet.contains(id)) continue;
            // 幂等守卫：同 asset + 同 level 已有 pending/running 任务则跳过，不重复入队
            if (aiParseTaskMapper.countActiveByAssetIdAndLevel(id, level) > 0) {
                log.debug("[ai-parse] batch skip asset={} level={}: already active", id, level);
                continue;
            }
            AiParseTask task = aiTaskEnqueueService.enqueue(
                    id, level, AiTaskEnqueueService.Trigger.MANUAL_BATCH, engineCode);
            // P1 只动 transcript_status，P2 只动 analysis_status，两条流水线独立
            if ("P1".equals(level)) {
                assetWriteMapper.updateTranscriptStatus(id, "pending");
            } else {
                assetWriteMapper.updateAnalysisStatus(id, "pending");
            }
            taskIds.add(task.getTaskId());
            queuedIds.add(id);
        }
        int queued = taskIds.size();
        int skipped = total - queued;

        log.info("[ai-parse] batch total={} queued={} skipped={} level={} engine={}",
                total, queued, skipped, level, engineCode);
        return new AiParseBatchResponse(taskIds, queuedIds, level, queued, skipped);
    }

    /** 返回当前配置的默认视觉模型（引擎列表已简化为单一自由输入模式）。 */
    public List<com.reels.module.ai.vision.VisionEngineDescriptor> listEngines() {
        // preset 列表已移除，返回空列表；前端 engineLabel() 直接展示模型名
        return java.util.List.of();
    }

    /**
     * 引擎解析优先级:显式参数 > workspace 设置 > yml 默认 > 第一个 available。
     *
     * <p>前端移除引擎下拉后,{@code rawEngine} 恒为 null,实际走 workspace 设置 → yml。</p>
     */
    private String resolveEngineWithWorkspaceOverride(String rawEngine) {
        if (rawEngine != null && !rawEngine.isBlank()) {
            return visionEngineRegistry.resolveEngineCode(rawEngine);
        }
        String wsOverride = aiModelSettingsService.resolveWorkspaceVisionDefault();
        return visionEngineRegistry.resolveEngineCode(wsOverride);
    }

    /**
     * level 默认值 P2;显式传 P0 拒绝(P0 是上传后自动跑的 ffprobe,不需要手动触发)。
     */
    private static String normalizeLevel(String raw) {
        if (raw == null || raw.isBlank()) return "P2";
        String l = raw.trim().toUpperCase();
        if (!"P1".equals(l) && !"P2".equals(l)) {
            throw ErrorCode.AI_PARSE_LEVEL_INVALID.toException();
        }
        return l;
    }

    // ---------- M2-Sprint3 · F2 qa→be · GET /ai-parse/tasks ----------

    public PageResult<AiParseTaskListItemDTO> listTasks(AiParseTaskListQuery q) {
        int page = (q.getPage() == null || q.getPage() < 1) ? 1 : q.getPage();
        int size = (q.getPageSize() == null || q.getPageSize() < 1) ? 20 : Math.min(q.getPageSize(), 50);
        int offset = (page - 1) * size;

        List<String> statuses = parseStatuses(q.getStatus());
        List<String> levels = parseLevels(q.getLevel());

        List<AiParseTaskListRow> rows = aiParseTaskMapper.listByWorkspace(statuses, levels, offset, size);
        long total = aiParseTaskMapper.countByWorkspace(statuses, levels);

        List<AiParseTaskListItemDTO> items = new ArrayList<>(rows.size());
        for (AiParseTaskListRow row : rows) {
            AiParseTaskListItemDTO dto = new AiParseTaskListItemDTO();
            dto.setId(row.getId());
            dto.setTaskId(row.getTaskId());
            dto.setAssetId(row.getAssetId());
            // SCRIPT_GEN 纯描述模式 assetId 为 null，JOIN 无结果，用默认名称兜底
            String assetName = row.getAssetName();
            if (assetName == null && "SCRIPT_GEN".equals(row.getLevel())) {
                assetName = "AI 脚本草稿";
            }
            dto.setAssetName(assetName);
            dto.setThumbnailUrl(assetPresigner.buildThumbnailUrl(row.getAssetThumbnailUrl()));
            dto.setLevel(row.getLevel());
            dto.setEngine(row.getEngine());
            dto.setStatus(row.getStatus());
            dto.setPriority(row.getPriority());
            dto.setErrorMessage(row.getErrorMessage());
            dto.setProgress(row.getProgress());
            dto.setProgressMessage(row.getProgressMessage());
            dto.setStartedAt(row.getStartedAt());
            dto.setFinishedAt(row.getFinishedAt());
            dto.setCreatedAt(row.getCreatedAt());
            dto.setFormat(row.getAssetFormat());
            dto.setDuration(row.getAssetDuration());
            dto.setResolution(row.getAssetResolution());
            dto.setFileSize(row.getAssetFileSize());
            dto.setSourceUrl(row.getAssetSourceUrl());
            dto.setScriptId(row.getScriptId());
            items.add(dto);
        }
        return PageResult.of(items, total, page, size);
    }

    /**
     * 删除未完成的解析任务（pending/failed 可删，running 中的不可删）。
     * 返回 true 表示删除成功。
     */
    @Transactional
    public boolean deleteTask(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        Long orgId = requireOrgId();
        Long wsId = requireWorkspaceId();
        // BE-001:DELETE 显式带租户条件,不能依赖 TenantSqlRewriter
        int deleted = aiParseTaskMapper.deleteByTaskId(taskId, orgId, wsId);
        if (deleted == 0) {
            // 0 行 = 任务不存在 OR 不在当前租户 OR 状态不允许删除。F5:跨租户一律返 404
            AiParseTask task = aiParseTaskMapper.findByTaskId(taskId);
            if (task == null
                    || !orgId.equals(task.getOrgId())
                    || !wsId.equals(task.getWorkspaceId())) {
                throw ErrorCode.AI_PARSE_TASK_NOT_FOUND.toException();
            }
            // 在租户内但状态不允许
            throw ErrorCode.AI_PARSE_TASK_NOT_DELETABLE.toException();
        }
        log.info("[ai-parse] deleted task={}", taskId);
        return true;
    }

    /**
     * 取消正在进行的解析任务:DB 标记 cancelled + 中断 Worker 线程。
     */
    @Transactional
    public boolean cancelTask(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        Long orgId = requireOrgId();
        Long wsId = requireWorkspaceId();
        // BE-001:UPDATE 显式带租户条件
        int updated = aiParseTaskMapper.markCancelled(taskId, orgId, wsId);
        if (updated == 0) {
            AiParseTask probe = aiParseTaskMapper.findByTaskId(taskId);
            if (probe == null
                    || !orgId.equals(probe.getOrgId())
                    || !wsId.equals(probe.getWorkspaceId())) {
                throw ErrorCode.AI_PARSE_TASK_NOT_FOUND.toException();
            }
            // 在租户内但已是终态,不需要取消
            return false;
        }
        // 尝试中断 Worker 线程(如果正在处理该任务)
        aiTaskWorker.cancelCurrentTask(taskId);
        // 按 level 更新对应 asset 状态字段：P1→transcript_status，其余→analysis_status
        // SCRIPT_GEN 没有关联 asset 时跳过，assetId=null 时也跳过
        AiParseTask task = aiParseTaskMapper.findByTaskId(taskId);
        if (task != null && task.getAssetId() != null && !"SCRIPT_GEN".equals(task.getLevel())) {
            if ("P1".equals(task.getLevel())) {
                assetWriteMapper.updateTranscriptStatus(task.getAssetId(), "failed");
            } else {
                assetWriteMapper.updateAnalysisStatus(task.getAssetId(), "failed");
            }
        }
        log.info("[ai-parse] cancelled task={}", taskId);
        return true;
    }

    /** BE-001:租户上下文必须存在,缺失视为未选工作区,触发 403。 */
    private Long requireOrgId() {
        Long v = TenantContext.orgId();
        if (v == null) throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        return v;
    }

    private Long requireWorkspaceId() {
        Long v = TenantContext.workspaceId();
        if (v == null) throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        return v;
    }

    /**
     * 一键清除已结束的任务记录(completed / cancelled / failed)。
     */
    @Transactional
    public int clearCompleted() {
        int deleted = aiParseTaskMapper.deleteCompletedAndCancelled();
        log.info("[ai-parse] cleared finished tasks (completed/cancelled/failed) count={}", deleted);
        return deleted;
    }

    /**
     * 解析 status 参数:
     *   - null 或空 → 默认 pending+running+failed(活跃集合)
     *   - "all"      → 空 list(mapper 不加 IN 过滤 · 全量)
     *   - "a,b,c"    → 按逗号拆分 · 验证白名单 · 非法值抛 400001
     */
    /**
     * 解析 level 参数:
     *   - null 或空 → 空 list(不过滤)
     *   - "P1,P2,P3" → 按逗号拆分 + 大写 + 白名单校验
     *   - "CAPTURE" → 单 element
     */
    private static List<String> parseLevels(String raw) {
        if (raw == null || raw.isBlank()) return Collections.emptyList();
        String[] parts = raw.split(",");
        List<String> out = new ArrayList<>(parts.length);
        for (String p : parts) {
            String s = p.trim().toUpperCase();
            if (s.isEmpty()) continue;
            if (!VALID_LEVELS.contains(s)) {
                throw ErrorCode.INVALID_PARAM.toException();
            }
            out.add(s);
        }
        return out;
    }

    private static List<String> parseStatuses(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_LIST_STATUSES;
        }
        if ("all".equalsIgnoreCase(raw.trim())) {
            return Collections.emptyList();
        }
        String[] parts = raw.split(",");
        List<String> out = new ArrayList<>(parts.length);
        for (String p : parts) {
            String s = p.trim().toLowerCase();
            if (s.isEmpty()) continue;
            if (!VALID_STATUSES.contains(s)) {
                throw ErrorCode.INVALID_PARAM.toException();
            }
            out.add(s);
        }
        if (out.isEmpty()) {
            return DEFAULT_LIST_STATUSES;
        }
        return out;
    }
}
