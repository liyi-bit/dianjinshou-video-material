package com.reels.module.dashboard.dto;

import lombok.Data;

/**
 * GET /api/v1/dashboard/kpi 响应 · 6 嵌套 section。
 *
 * script/review section M1 固定全 0(Java 字段 = 0L 初始化,service 层直接 new 即可)。
 */
@Data
public class KpiDTO {

    private String scope;                    // "workspace" | "org" · 回显

    private AssetKpi asset;
    private AiKpi ai;
    private ScriptKpi script;
    private ReviewKpi review;
    private StorageKpi storage;
    private TeamKpi team;

    @Data
    public static class AssetKpi {
        private Long total;
        private Long addedToday;              // D2 今日采集
        private Long pendingReview;           // D2 待评分
    }

    @Data
    public static class AiKpi {
        private Long totalAnalyzed;
        private Long p0Count;
        private Long p1Count;
        private Long p2Count;
        private Long todayTriggered;          // 今日 P1/P2 任务数
    }

    /** M1 固定 0 · M2 script 表上线后填 */
    @Data
    public static class ScriptKpi {
        private Long total = 0L;
        private Long drafts = 0L;
        private Long submitted = 0L;
    }

    /** M1 固定 0 · M2 review 表上线后填 */
    @Data
    public static class ReviewKpi {
        private Long pending = 0L;
        private Long approved = 0L;
        private Long rejected = 0L;
    }

    @Data
    public static class StorageKpi {
        private Long totalBytes;
        private Long quotaBytes;              // M1 null · M5 订阅配额
        private Long fileCount;
    }

    @Data
    public static class TeamKpi {
        private Long memberCount;
        private Long activeToday;             // last_accessed_at >= today
    }
}
