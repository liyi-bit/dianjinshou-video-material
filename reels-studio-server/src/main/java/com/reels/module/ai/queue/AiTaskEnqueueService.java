package com.reels.module.ai.queue;

import com.reels.common.CodeGenerator;
import com.reels.common.tenant.TenantContext;
import com.reels.config.AiInfraProperties;
import com.reels.module.ai.entity.AiParseTask;
import com.reels.module.ai.mapper.AiParseTaskMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AI 分析任务入队服务(M1-Sprint3 TASK-M1-011 Phase 1 建骨架 → M1-012 Phase 3 补 Stream 发布)。
 *
 * <p>F3 调整 2 · 优先级队列设计(4 路 Redis Stream):</p>
 * <ul>
 *   <li>P0 用户手动深度分析     → 优先级 0,Stream {@code ai:queue:p0}</li>
 *   <li>P1 脚本引用自动分析(M2)→ 优先级 1,Stream {@code ai:queue:p1}</li>
 *   <li>P2 上传后自动分析       → 优先级 2,Stream {@code ai:queue:p2}</li>
 *   <li>P3 批量导入             → 优先级 3,Stream {@code ai:queue:p3}</li>
 * </ul>
 *
 * <p>两条入队路径:</p>
 * <ol>
 *   <li>{@link #enqueue(Long, String, Trigger)} —— 走 F3 canonical 映射(controller / watcher 用)</li>
 *   <li>{@link #enqueue(Long, String, int)} —— 显式 priority 覆写,M1-008 上传链路用,
 *       保持 27/27 curl 基线不变(P0→1 / P1→3)</li>
 * </ol>
 *
 * <p>M1-012 骨架阶段 {@code reels.ai.worker.stream-publish=false},XADD 被跳过;
 * 中段联调时 enabled + streamPublish 同时打开,Worker 线程开始消费。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiTaskEnqueueService {

    private final AiParseTaskMapper aiParseTaskMapper;
    private final StringRedisTemplate redisTemplate;
    private final AiInfraProperties aiInfraProperties;
    private final AiWorkerWakeupSignal wakeupSignal;

    /**
     * 按触发场景入队(canonical 路径)。
     *
     * <p>M1-021(调整 4 反转附属):只有 {@link Trigger#MANUAL_SINGLE} / {@link Trigger#MANUAL_BATCH}
     * 属于 M1 之后的有效调用。若 trigger 命中旧的 {@code MANUAL_DEEP / SCRIPT_REF / UPLOAD_AUTO
     * / BATCH_IMPORT} 分支(全部已标 {@code @Deprecated}),打 WARN 以便偶发回放被注意到。
     * 仍正常 XADD 保留向前兼容。</p>
     */
    public AiParseTask enqueue(Long assetId, String level, Trigger trigger) {
        return enqueue(assetId, level, trigger, null);
    }

    /** M2 · 带 engine 参数的入队,engineCode=null 时 Pipeline 走默认引擎。 */
    public AiParseTask enqueue(Long assetId, String level, Trigger trigger, String engineCode) {
        if (trigger != Trigger.MANUAL_SINGLE && trigger != Trigger.MANUAL_BATCH) {
            log.warn("[ai-enqueue] trigger {} 已被调整 4 弃用(M1-021),不应有新调用方。asset={} level={}",
                    trigger, assetId, level);
        }
        return doEnqueue(assetId, level, trigger.priority, trigger.name(), engineCode);
    }

    /**
     * 按显式 priority 入队(M1-008 基线兼容路径)。
     */
    public AiParseTask enqueue(Long assetId, String level, int priority) {
        return doEnqueue(assetId, level, priority, "EXPLICIT", null);
    }

    private AiParseTask doEnqueue(Long assetId, String level, int priority, String source, String engineCode) {
        AiParseTask task = new AiParseTask();
        task.setTaskId(CodeGenerator.next("AI-TASK"));
        task.setOrgId(TenantContext.orgId());
        task.setWorkspaceId(TenantContext.workspaceId());
        task.setAssetId(assetId);
        task.setLevel(level);
        task.setEngine(engineCode);
        task.setStatus("pending");
        task.setPriority(priority);
        aiParseTaskMapper.insert(task);

        AiInfraProperties.Worker cfg = aiInfraProperties.getWorker();
        if (cfg.isStreamPublish()) {
            // P3.6 修复:必须在调用方事务 commit 之后才 XADD,否则 Worker 立刻消费但
            // 看不到刚插入的 task 行(读未提交),直接 ack drop,任务永远停在 pending。
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        publishToStream(task, assetId, level, priority, source, cfg);
                    }
                });
            } else {
                // 没有外层事务,立即推
                publishToStream(task, assetId, level, priority, source, cfg);
            }
        } else {
            log.info("[ai-enqueue] task={} asset={} level={} priority={} source={} (stream publish disabled)",
                    task.getTaskId(), assetId, level, priority, source);
        }
        return task;
    }

    private void publishToStream(AiParseTask task, Long assetId, String level, int priority, String source, AiInfraProperties.Worker cfg) {
        try {
            String streamKey = cfg.getStreamKeyPrefix() + ":p" + priority;
            Map<String, String> payload = new LinkedHashMap<>();
            payload.put("taskId", task.getTaskId());
            payload.put("assetId", String.valueOf(assetId));
            payload.put("level", level);
            payload.put("orgId", String.valueOf(task.getOrgId()));
            payload.put("workspaceId", String.valueOf(task.getWorkspaceId()));
            MapRecord<String, String, String> record = StreamRecords.mapBacked(payload)
                    .withStreamKey(streamKey);
            RecordId id = redisTemplate.opsForStream().add(record);
            log.info("[ai-enqueue] task={} asset={} level={} priority={} source={} streamKey={} recordId={}",
                    task.getTaskId(), assetId, level, priority, source, streamKey, id);
        } catch (Exception e) {
            log.warn("[ai-enqueue] stream publish failed task={} err={}",
                    task.getTaskId(), e.getMessage());
        }
        // 无论 XADD 是否成功，都唤醒 Worker 立即检查队列
        wakeupSignal.signal();
    }

    /**
     * P3.6 救援:把指定 taskId 重新推回 Redis Stream(用于卡死的 pending 任务恢复)。
     */
    public void republish(AiParseTask task) {
        AiInfraProperties.Worker cfg = aiInfraProperties.getWorker();
        if (!cfg.isStreamPublish()) return;
        publishToStream(task, task.getAssetId(), task.getLevel(),
                task.getPriority() != null ? task.getPriority() : 1, "REPUBLISH", cfg);
    }

    /**
     * SCRIPT_GEN 专用入队方法。
     * <p>生成参数序列化为 JSON 存入 result_summary 字段，Worker 取出后还原给 ScriptGenHandler。</p>
     * <p>幂等守卫：同一 assetId 已有 pending/running SCRIPT_GEN 任务时抛 AI_PARSE_BUSY(400005)，拒绝重复入队。纯描述模式 assetId=null 时跳过检查。</p>
     */
    @org.springframework.transaction.annotation.Transactional
    public AiParseTask enqueueScriptGen(Long assetId, String scriptName,
                                        String style, Integer targetDuration, String userPrompt) {
        // 幂等守卫：同 asset 已有 pending/running SCRIPT_GEN 任务时直接拒绝，防止重复生成多份草稿
        // 纯描述模式 assetId 为 null，跳过检查（每次纯描述生成都是独立任务）
        if (assetId != null) {
            int active = aiParseTaskMapper.countActiveByAssetIdAndLevel(assetId, "SCRIPT_GEN");
            if (active > 0) {
                throw com.reels.common.ErrorCode.AI_PARSE_BUSY.toException();
            }
        }

        // 参数序列化到 resultSummary（复用现有列，避免新增迁移）
        java.util.Map<String, Object> params = new java.util.LinkedHashMap<>();
        params.put("scriptName", scriptName != null ? scriptName : "AI 脚本草稿");
        params.put("style", style);
        params.put("targetDuration", targetDuration);
        params.put("prompt", userPrompt);
        String paramsJson;
        try {
            paramsJson = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(params);
        } catch (Exception e) {
            paramsJson = "{}";
        }

        AiParseTask task = new AiParseTask();
        task.setTaskId(CodeGenerator.next("AI-TASK"));
        task.setOrgId(TenantContext.orgId());
        task.setWorkspaceId(TenantContext.workspaceId());
        task.setAssetId(assetId);
        task.setUserId(TenantContext.userId());
        task.setLevel("SCRIPT_GEN");
        task.setStatus("pending");
        task.setPriority(1);
        task.setResultSummary(paramsJson);
        aiParseTaskMapper.insert(task);

        AiInfraProperties.Worker cfg = aiInfraProperties.getWorker();
        if (cfg.isStreamPublish()) {
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        publishToStream(task, assetId, "SCRIPT_GEN", 1, "SCRIPT_GEN_ENQUEUE", cfg);
                    }
                });
            } else {
                publishToStream(task, assetId, "SCRIPT_GEN", 1, "SCRIPT_GEN_ENQUEUE", cfg);
            }
        }
        log.info("[ai-enqueue] SCRIPT_GEN task={} asset={} scriptName={}", task.getTaskId(), assetId, scriptName);
        return task;
    }

    /**
     * 触发场景 → 优先级数字映射。
     *
     * <p>M1-019 调整 4 反转后,优先级实际只剩两路:</p>
     * <ul>
     *   <li>{@link #MANUAL_SINGLE}(1)单条手动触发(原 P0 槽位)</li>
     *   <li>{@link #MANUAL_BATCH}(3)批量手动触发(原 P1 槽位)</li>
     * </ul>
     *
     * <p>其余 {@link #MANUAL_DEEP} / {@link #SCRIPT_REF} / {@link #UPLOAD_AUTO} / {@link #BATCH_IMPORT}
     * 已无调用方,保留枚举为的是向前兼容。Worker 仍会消费 {@code ai:queue:p0..p3} 4 路 Stream,
     * 但 M1 之后只有 p1 / p3 会有任务投递。</p>
     */
    public enum Trigger {
        /** P1 单条手动触发(M1-019 新增,用户在详情面板点 [开始 AI 解析])。 */
        MANUAL_SINGLE(1),
        /** P3 批量手动触发(M1-019 新增,用户在列表多选 + [批量 AI 解析])。 */
        MANUAL_BATCH(3),

        /** @deprecated M1-019 后无调用方,保留以防回放。 */
        @Deprecated
        MANUAL_DEEP(0),
        /** @deprecated M1-019 后无调用方。 */
        @Deprecated
        SCRIPT_REF(1),
        /** @deprecated M1-019 后无调用方(调整 4 后上传不再自动入 P1)。 */
        @Deprecated
        UPLOAD_AUTO(2),
        /** @deprecated M1-019 后无调用方。 */
        @Deprecated
        BATCH_IMPORT(3),
        /** P1 脚本生成（用户在素材详情页触发 AI 脚本生成） */
        SCRIPT_GEN(1);

        public final int priority;

        Trigger(int priority) {
            this.priority = priority;
        }
    }
}
