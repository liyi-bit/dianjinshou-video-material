package com.reels.module.ai.job;

import com.reels.common.tenant.TenantContext;
import com.reels.module.ai.mapper.AiParseTaskMapper;
import com.reels.module.breakdown.mapper.BreakdownHotspotTaskMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 每天 0 点清理历史任务记录。
 *
 * <p>规则：两张表分别判断，总行数超过 1000 条时才清理 30 天前的终态任务
 * （pending/running 始终保留，不在清理范围）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TaskCleanupJob {

    private static final int KEEP_DAYS = 30;
    private static final long CLEANUP_THRESHOLD = 1000;

    private final AiParseTaskMapper aiParseTaskMapper;
    private final BreakdownHotspotTaskMapper hotspotTaskMapper;

    @Scheduled(cron = "0 0 0 * * ?")
    public void run() {
        // 超管身份，跳过租户 SQL 过滤，全局操作
        TenantContext.set(TenantContext.Ctx.builder().superAdmin(Boolean.TRUE).build());
        try {
            cleanAiParseTasks();
            cleanHotspotTasks();
        } finally {
            TenantContext.clear();
        }
    }

    private void cleanAiParseTasks() {
        long total = aiParseTaskMapper.countAll();
        if (total <= CLEANUP_THRESHOLD) {
            log.info("[task-cleanup] ai_parse_task total={}, 未达阈值 {}，跳过清理", total, CLEANUP_THRESHOLD);
            return;
        }
        int deleted = aiParseTaskMapper.deleteOlderThan(KEEP_DAYS);
        log.info("[task-cleanup] ai_parse_task total={}, 删除 {} 天前记录 {} 条", total, KEEP_DAYS, deleted);
    }

    private void cleanHotspotTasks() {
        long total = hotspotTaskMapper.countAll();
        if (total <= CLEANUP_THRESHOLD) {
            log.info("[task-cleanup] breakdown_hotspot_task total={}, 未达阈值 {}，跳过清理", total, CLEANUP_THRESHOLD);
            return;
        }
        int deleted = hotspotTaskMapper.deleteOlderThan(KEEP_DAYS);
        log.info("[task-cleanup] breakdown_hotspot_task total={}, 删除 {} 天前记录 {} 条", total, KEEP_DAYS, deleted);
    }
}
