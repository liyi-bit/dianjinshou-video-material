package com.reels.module.ai;

import com.reels.module.ai.mapper.AiParseTaskMapper;
import com.reels.module.asset.mapper.AssetWriteMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * AI 解析脏数据清理器。
 *
 * <p><b>防线一（启动时）：</b>服务重启时，所有 status=running 的 ai_parse_task
 * 和 analysis_status/transcript_status=analyzing 的 asset 必然未完成，
 * 在 ApplicationReadyEvent 触发后立即重置，避免 UI 永久显示"解析中"。</p>
 *
 * <p><b>防线二（定时）：</b>每 30 分钟扫描一次，将滞留超过 {@value #STALE_HOURS} 小时
 * 的 pending/running/analyzing 记录重置为 failed/not_parsed。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiStaleTaskCleaner implements ApplicationListener<ApplicationReadyEvent> {

    /** 超过此时长（小时）仍未完成的任务视为脏数据。P2 视觉分析通常在几分钟内完成。 */
    private static final int STALE_HOURS = 2;

    private final AiParseTaskMapper taskMapper;
    private final AssetWriteMapper assetWriteMapper;

    /** 防线一：服务启动后立即清理 running 态脏数据。 */
    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        int tasks       = taskMapper.resetRunningToFailed();
        int assets      = assetWriteMapper.resetAnalyzingToNotParsed();
        int transcripts = assetWriteMapper.resetTranscriptAnalyzingToNotParsed();
        if (tasks > 0 || assets > 0 || transcripts > 0) {
            log.warn("[stale-cleaner] startup reset — tasks={} assets={} transcripts={}",
                    tasks, assets, transcripts);
        }
    }

    /** 防线二：每 30 分钟扫描一次，清理超过 {} 小时的滞留记录。 */
    @Scheduled(fixedRate = 30 * 60 * 1000L)
    public void cleanStale() {
        int tasks       = taskMapper.resetStaleToFailed(STALE_HOURS);
        int assets      = assetWriteMapper.resetStaleAnalysisStatusToNotParsed(STALE_HOURS);
        int transcripts = assetWriteMapper.resetStaleTranscriptStatusToNotParsed(STALE_HOURS);
        if (tasks > 0 || assets > 0 || transcripts > 0) {
            log.warn("[stale-cleaner] periodic reset (>{}h) — tasks={} assets={} transcripts={}",
                    STALE_HOURS, tasks, assets, transcripts);
        }
    }
}
