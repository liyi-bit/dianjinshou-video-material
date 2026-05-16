package com.reels.module.ai.queue;

import com.reels.common.tenant.TenantContext;
import com.reels.config.AiInfraProperties;
import com.reels.module.ai.AiAnalysisPipeline;
import com.reels.module.ai.entity.AiParseTask;
import com.reels.module.ai.handler.ScriptGenHandler;
import com.reels.module.ai.mapper.AiParseTaskMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

/**
 * AI 任务 Worker(M1-Sprint3 TASK-M1-012 骨架)。
 *
 * <p>按优先级顺序 {@code p0 → p1 → p2 → p3} 轮询 4 路 Redis Stream,拿到任务后
 * 设置 TenantContext(system superAdmin)→ 调 {@link AiAnalysisPipeline} 对应级别
 * 的方法 → XACK。</p>
 *
 * <p>默认 {@code reels.ai.worker.enabled=false},Bean 创建但 {@link #start} 不启动
 * 线程。M1-012 中段联调时打开开关,真正开始消费。</p>
 *
 * <p>当前骨架已具备:</p>
 * <ul>
 *   <li>消费者组自动创建</li>
 *   <li>按优先级顺序 poll</li>
 *   <li>payload 解析 + TenantContext 注入 + pipeline 调用</li>
 *   <li>成功 XACK / 失败 pipeline 内部已 markFailed</li>
 *   <li>{@code shutdown hook} 优雅退出</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiTaskWorker {

    private static final int[] PRIORITIES = {0, 1, 2, 3};

    private final StringRedisTemplate redisTemplate;
    private final AiInfraProperties aiInfraProperties;
    private final AiAnalysisPipeline pipeline;
    private final AiParseTaskMapper taskMapper;
    private final AiTaskEnqueueService enqueueService;
    private final ScriptGenHandler scriptGenHandler;
    private final AiWorkerWakeupSignal wakeupSignal;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private Thread workerThread;
    private Thread rescuerThread;
    private volatile String currentTaskId;
    private volatile Thread currentTaskThread;

    @PostConstruct
    public void start() {
        AiInfraProperties.Worker cfg = aiInfraProperties.getWorker();
        if (!cfg.isEnabled()) {
            log.info("[ai-worker] disabled (reels.ai.worker.enabled=false),skeleton only");
            return;
        }
        running.set(true);
        ensureConsumerGroups();
        workerThread = new Thread(this::loop, "ai-worker-" + cfg.getConsumerName());
        wakeupSignal.register(workerThread);
        workerThread.setDaemon(true);
        workerThread.start();
        // P3.6 救援线程:每 30 秒扫一次卡死的 pending 任务,重新入队
        rescuerThread = new Thread(this::rescueLoop, "ai-rescuer-" + cfg.getConsumerName());
        rescuerThread.setDaemon(true);
        rescuerThread.start();
        log.info("[ai-worker] started consumer={} group={} (with rescuer)",
                cfg.getConsumerName(), cfg.getConsumerGroup());
    }

    /** P3.6 · 周期性把卡死的 pending 任务重新推回 Stream,自愈竞态 / Worker 重启遗留 */
    private void rescueLoop() {
        // 启动后先等 10 秒再跑第一次,避开应用启动期的 ai_parse_task 还未创建好的窗口
        try { Thread.sleep(10_000); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); return; }
        while (running.get() && !Thread.currentThread().isInterrupted()) {
            try {
                java.util.List<com.reels.module.ai.entity.AiParseTask> stuck = taskMapper.findStuckPending(20);
                if (stuck != null && !stuck.isEmpty()) {
                    log.info("[ai-rescuer] found {} stuck pending tasks, republishing", stuck.size());
                    for (com.reels.module.ai.entity.AiParseTask t : stuck) {
                        try {
                            enqueueService.republish(t);
                        } catch (Exception e) {
                            log.warn("[ai-rescuer] republish failed task={} err={}", t.getTaskId(), e.getMessage());
                        }
                    }
                }
            } catch (Exception e) {
                log.warn("[ai-rescuer] scan err={}", e.getMessage());
            }
            try { Thread.sleep(30_000); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); return; }
        }
    }

    /**
     * 强制取消正在处理的任务:如果 Worker 当前正在处理指定 taskId,中断其线程。
     */
    public void cancelCurrentTask(String taskId) {
        if (taskId == null) return;
        if (taskId.equals(currentTaskId) && currentTaskThread != null) {
            log.info("[ai-worker] interrupting thread for task={}", taskId);
            currentTaskThread.interrupt();
        }
    }

    @PreDestroy
    public void stop() {
        if (!running.getAndSet(false)) return;
        if (workerThread != null) workerThread.interrupt();
        if (rescuerThread != null) rescuerThread.interrupt();
        log.info("[ai-worker] stopped");
    }

    private void ensureConsumerGroups() {
        AiInfraProperties.Worker cfg = aiInfraProperties.getWorker();
        for (int p : PRIORITIES) {
            String key = cfg.getStreamKeyPrefix() + ":p" + p;
            try {
                redisTemplate.opsForStream().createGroup(key, ReadOffset.from("0"), cfg.getConsumerGroup());
                log.info("[ai-worker] created group={} on stream={}", cfg.getConsumerGroup(), key);
            } catch (Exception e) {
                // 已存在抛 BUSYGROUP,静默
                log.debug("[ai-worker] group exists or stream empty: {}", key);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void loop() {
        AiInfraProperties.Worker cfg = aiInfraProperties.getWorker();
        // 非阻塞读：入队时通过 wakeupSignal 主动唤醒，无需 BLOCK 等待
        StreamReadOptions opts = StreamReadOptions.empty().count(1);
        Consumer consumer = Consumer.from(cfg.getConsumerGroup(), cfg.getConsumerName());

        while (running.get() && !Thread.currentThread().isInterrupted()) {
            boolean anyHandled = false;
            for (int p : PRIORITIES) {
                if (!running.get()) break;
                String key = cfg.getStreamKeyPrefix() + ":p" + p;
                try {
                    List<MapRecord<String, Object, Object>> records = redisTemplate.opsForStream()
                            .read(consumer, opts, StreamOffset.create(key, ReadOffset.lastConsumed()));
                    if (records == null || records.isEmpty()) continue;
                    for (MapRecord<String, Object, Object> record : records) {
                        handle(record, key, cfg.getConsumerGroup());
                        anyHandled = true;
                    }
                    // 只处理最高优先级的一条后立即重头扫起，保证 P0 永远先行
                    if (anyHandled) break;
                } catch (Exception e) {
                    if (!running.get()) break;
                    log.warn("[ai-worker] read failed stream={} err={}", key, e.getMessage());
                    try { Thread.sleep(200); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
                }
            }
            if (!anyHandled) {
                // 4 路均空：park 最多 2 秒，由 wakeupSignal.signal() 提前唤醒
                LockSupport.parkNanos(TimeUnit.SECONDS.toNanos(2));
                // 清除中断标志（interrupt() 用于 stop()，不应影响下次循环的 Redis 操作）
                Thread.interrupted();
            }
        }
    }

    private void handle(MapRecord<String, Object, Object> record, String streamKey, String group) {
        Map<Object, Object> payload = record.getValue();
        String taskId = String.valueOf(payload.get("taskId"));
        String level = String.valueOf(payload.get("level"));
        Long orgId = longOrNull(payload.get("orgId"));
        Long workspaceId = longOrNull(payload.get("workspaceId"));
        log.info("[ai-worker] consume stream={} taskId={} level={}", streamKey, taskId, level);

        // 1. 设置租户上下文(worker 系统身份)
        TenantContext.set(TenantContext.Ctx.builder()
                .orgId(orgId)
                .workspaceId(workspaceId)
                .superAdmin(Boolean.TRUE)
                .build());
        currentTaskId = taskId;
        currentTaskThread = Thread.currentThread();
        try {
            // 2. 校验 task 是否仍存在 / 未取消
            AiParseTask task = taskMapper.findByTaskId(taskId);
            if (task == null) {
                log.warn("[ai-worker] task not found, ack drop: {}", taskId);
            } else if ("cancelled".equals(task.getStatus()) || "completed".equals(task.getStatus())) {
                log.warn("[ai-worker] task already terminal, ack drop: {} status={}",
                        taskId, task.getStatus());
            } else {
                // 3. 调用 pipeline 对应级别
                switch (level) {
                    case "P0" -> pipeline.runP0(taskId);
                    case "P1" -> pipeline.runP1(taskId);
                    case "P2" -> pipeline.runP2(taskId);
                    case "CAPTURE" -> pipeline.runCapture(taskId);  // P3.6 浏览器插件采集
                    case "SCRIPT_GEN" -> {
                        // SCRIPT_GEN：pipeline 不处理此 level，Worker 直接管理状态机
                        // 重新注入发起用户的 userId，满足 script.created_by NOT NULL 约束
                        if (task.getUserId() != null) {
                            TenantContext.set(TenantContext.Ctx.builder()
                                    .orgId(orgId)
                                    .workspaceId(workspaceId)
                                    .userId(task.getUserId())
                                    .superAdmin(Boolean.TRUE)
                                    .build());
                        }
                        taskMapper.markRunning(taskId);
                        try {
                            scriptGenHandler.handle(task);
                            taskMapper.markCompleted(taskId, "脚本生成完成");
                        } catch (Exception sgEx) {
                            String errMsg = sgEx.getMessage();
                            taskMapper.markFailed(taskId,
                                    errMsg != null ? errMsg.substring(0, Math.min(500, errMsg.length())) : "脚本生成失败");
                            log.warn("[ai-worker] SCRIPT_GEN failed taskId={} err={}", taskId, sgEx.getMessage());
                        }
                    }
                    default -> log.warn("[ai-worker] unknown level={} taskId={}", level, taskId);
                }
            }
        } catch (Exception e) {
            // pipeline 内部已 markFailed / markCancelled;worker 只保证 stream 消费不卡死
            log.warn("[ai-worker] pipeline failed task={} err={}", taskId, e.getMessage());
            // 清除中断标志(避免影响下一个任务的 Redis 操作)
            Thread.interrupted();
        } finally {
            currentTaskId = null;
            currentTaskThread = null;
            TenantContext.clear();
            try {
                redisTemplate.opsForStream().acknowledge(streamKey, group, record.getId());
            } catch (Exception ackErr) {
                log.warn("[ai-worker] ack failed stream={} id={} err={}",
                        streamKey, record.getId(), ackErr.getMessage());
            }
        }
    }

    private static Long longOrNull(Object v) {
        if (v == null) return null;
        try {
            return Long.parseLong(String.valueOf(v));
        } catch (Exception e) {
            return null;
        }
    }
}
