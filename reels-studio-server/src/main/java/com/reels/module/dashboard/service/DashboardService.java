package com.reels.module.dashboard.service;

import com.reels.common.ErrorCode;
import com.reels.common.tenant.TenantContext;
import com.reels.module.dashboard.dto.KpiDTO;
import com.reels.module.dashboard.dto.KpiQuery;
import com.reels.module.dashboard.dto.TodoItemDTO;
import com.reels.module.dashboard.dto.TrendDTO;
import com.reels.module.dashboard.dto.TrendQuery;
import com.reels.module.dashboard.entity.TodoItemRow;
import com.reels.module.dashboard.mapper.DashboardMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * M1-018 仪表盘 service · 3 端点(kpi / trend / todos)。
 *
 * scope=org 需额外权限(org_admin / ws_admin / super_admin),service 层前置校验。
 * trend 所有 mapper 不走 @TenantScoped · 手写 org_id + workspace_id。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final Map<String, Integer> PRIORITY_RANK = Map.of(
        "high", 0, "normal", 1, "low", 2);

    private final DashboardMapper mapper;

    // ================================================================
    // kpi
    // ================================================================

    public KpiDTO kpi(KpiQuery query) {
        requireContext();
        String scope = normalizeScope(query.getScope());
        Long orgId = TenantContext.orgId();

        if ("org".equals(scope)) {
            checkOrgScopePermission();
        }

        KpiDTO dto = new KpiDTO();
        dto.setScope(scope);

        // ---- asset section ----
        KpiDTO.AssetKpi asset = new KpiDTO.AssetKpi();
        if ("workspace".equals(scope)) {
            asset.setTotal(mapper.assetTotal());
            asset.setAddedToday(mapper.assetAddedToday());
            asset.setPendingReview(mapper.assetPendingReview());
        } else {
            asset.setTotal(mapper.assetTotalOrg(orgId));
            asset.setAddedToday(mapper.assetAddedTodayOrg(orgId));
            asset.setPendingReview(mapper.assetPendingReviewOrg(orgId));
        }
        dto.setAsset(asset);

        // ---- ai section ----
        KpiDTO.AiKpi ai = new KpiDTO.AiKpi();
        Map<String, Long> aiStats = mapToLong("workspace".equals(scope)
            ? mapper.aiAssetStats()
            : mapper.aiAssetStatsOrg(orgId));
        ai.setTotalAnalyzed(aiStats.getOrDefault("totalAnalyzed", 0L));
        ai.setP0Count(aiStats.getOrDefault("p0Count", 0L));
        ai.setP1Count(aiStats.getOrDefault("p1Count", 0L));
        ai.setP2Count(aiStats.getOrDefault("p2Count", 0L));
        ai.setTodayTriggered("workspace".equals(scope)
            ? mapper.aiTodayTriggered()
            : mapper.aiTodayTriggeredOrg(orgId));
        dto.setAi(ai);

        // ---- script section ----
        KpiDTO.ScriptKpi script = new KpiDTO.ScriptKpi();
        Map<String, Long> scriptStats = mapToLong("workspace".equals(scope)
            ? mapper.scriptKpiStats()
            : mapper.scriptKpiStatsOrg(orgId));
        script.setTotal(scriptStats.getOrDefault("total", 0L));
        script.setDrafts(scriptStats.getOrDefault("drafts", 0L));
        script.setSubmitted(scriptStats.getOrDefault("submitted", 0L));
        dto.setScript(script);

        // ---- review section ----
        KpiDTO.ReviewKpi review = new KpiDTO.ReviewKpi();
        Map<String, Long> reviewStats = mapToLong("workspace".equals(scope)
            ? mapper.reviewKpiStats()
            : mapper.reviewKpiStatsOrg(orgId));
        review.setPending(reviewStats.getOrDefault("pending", 0L));
        review.setApproved(reviewStats.getOrDefault("approved", 0L));
        review.setRejected(reviewStats.getOrDefault("rejected", 0L));
        dto.setReview(review);

        // ---- storage section ----
        KpiDTO.StorageKpi storage = new KpiDTO.StorageKpi();
        Map<String, Long> storageStats = mapToLong("workspace".equals(scope)
            ? mapper.storageStats()
            : mapper.storageStatsOrg(orgId));
        storage.setTotalBytes(storageStats.getOrDefault("totalBytes", 0L));
        storage.setFileCount(storageStats.getOrDefault("fileCount", 0L));
        storage.setQuotaBytes(null);  // M1 固定 null
        dto.setStorage(storage);

        // ---- team section ----
        KpiDTO.TeamKpi team = new KpiDTO.TeamKpi();
        if ("workspace".equals(scope)) {
            team.setMemberCount(mapper.teamMemberCount());
            team.setActiveToday(mapper.teamActiveToday());
        } else {
            team.setMemberCount(mapper.teamMemberCountOrg(orgId));
            team.setActiveToday(mapper.teamActiveTodayOrg(orgId));
        }
        dto.setTeam(team);

        return dto;
    }

    // ================================================================
    // trend
    // ================================================================

    public TrendDTO trend(TrendQuery query) {
        requireContext();
        String scope = normalizeScope(query.getScope());
        if ("org".equals(scope)) {
            checkOrgScopePermission();
        }

        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        int days = parseDays(query.getRange());

        OffsetDateTime endAt = OffsetDateTime.now();
        OffsetDateTime startAt = endAt.minusDays(days - 1L).truncatedTo(ChronoUnit.DAYS);

        List<Map<String, Object>> rows;
        String unit;
        switch (query.getMetric()) {
            case "asset.added" -> {
                rows = "workspace".equals(scope)
                    ? mapper.trendAssetAdded(orgId, wsId, days)
                    : mapper.trendAssetAddedOrg(orgId, days);
                unit = "count";
            }
            case "ai.analyzed" -> {
                rows = "workspace".equals(scope)
                    ? mapper.trendAiAnalyzed(orgId, wsId, days)
                    : mapper.trendAiAnalyzedOrg(orgId, days);
                unit = "count";
            }
            case "storage.bytes" -> {
                rows = "workspace".equals(scope)
                    ? mapper.trendStorageBytes(orgId, wsId, days)
                    : mapper.trendStorageBytesOrg(orgId, days);
                unit = "bytes";
            }
            default -> throw ErrorCode.INVALID_PARAM.toException();
        }

        List<TrendDTO.Bucket> buckets = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            buckets.add(new TrendDTO.Bucket(
                toOffsetDateTime(r.get("ts")),
                ((Number) r.get("value")).longValue()));
        }

        TrendDTO dto = new TrendDTO();
        dto.setMetric(query.getMetric());
        dto.setRange(query.getRange());
        dto.setUnit(unit);
        dto.setStartAt(startAt);
        dto.setEndAt(endAt);
        dto.setBuckets(buckets);
        return dto;
    }

    // ================================================================
    // todos
    // ================================================================

    public List<TodoItemDTO> todos(Integer limit) {
        requireContext();
        int safeLimit = (limit == null || limit < 1) ? 20 : Math.min(limit, 50);

        List<TodoItemDTO> combined = new ArrayList<>();

        // 1. ai-task.failed · high priority
        for (TodoItemRow r : mapper.todoAiTaskFailed(safeLimit)) {
            TodoItemDTO dto = new TodoItemDTO();
            dto.setId("ai-task:" + r.getTaskId());
            dto.setSource("ai-task");
            dto.setType("ai-task.failed");
            dto.setTitle("AI 解析失败:" + r.getAssetTitle());
            dto.setSubtitle(r.getErrorMessage());
            dto.setLink("/library/asset/" + r.getAssetDbId() + "?tab=ai");
            dto.setCreatedAt(r.getCreatedAt());
            dto.setPriority("high");
            combined.add(dto);
        }

        // 2. asset.pending_review · normal priority
        for (TodoItemRow r : mapper.todoAssetPendingReview(safeLimit)) {
            TodoItemDTO dto = new TodoItemDTO();
            dto.setId("asset:" + r.getAssetDbId());
            dto.setSource("asset");
            dto.setType("asset.pending_review");
            dto.setTitle("待拉片:" + r.getAssetTitle());
            dto.setSubtitle(null);
            dto.setLink("/library/asset/" + r.getAssetDbId() + "?tab=review");
            dto.setCreatedAt(r.getCreatedAt());
            dto.setPriority("normal");
            combined.add(dto);
        }

        // 排序:priority rank asc + createdAt desc
        combined.sort(Comparator
            .comparingInt((TodoItemDTO d) -> PRIORITY_RANK.getOrDefault(d.getPriority(), 3))
            .thenComparing(TodoItemDTO::getCreatedAt, Comparator.reverseOrder()));

        return combined.size() > safeLimit ? combined.subList(0, safeLimit) : combined;
    }

    // ================================================================
    // helpers
    // ================================================================

    private void requireContext() {
        if (TenantContext.orgId() == null || TenantContext.workspaceId() == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
    }

    private String normalizeScope(String scope) {
        return (scope == null || scope.isBlank()) ? "workspace" : scope;
    }

    private void checkOrgScopePermission() {
        if (TenantContext.isSuperAdmin()) return;
        String role = TenantContext.role();
        if (!"org_admin".equals(role) && !"ws_admin".equals(role)) {
            throw ErrorCode.NO_PERMISSION.toException();
        }
    }

    private int parseDays(String range) {
        return switch (range) {
            case "7d"  -> 7;
            case "30d" -> 30;
            case "90d" -> 90;
            default    -> throw ErrorCode.INVALID_PARAM.toException();
        };
    }

    private OffsetDateTime toOffsetDateTime(Object ts) {
        if (ts == null) return null;
        if (ts instanceof OffsetDateTime odt) return odt;
        if (ts instanceof java.sql.Timestamp t) {
            return t.toInstant().atOffset(ZoneOffset.UTC);
        }
        if (ts instanceof java.time.Instant ins) {
            return ins.atOffset(ZoneOffset.UTC);
        }
        return null;
    }

    private Map<String, Long> mapToLong(Map<String, Object> raw) {
        Map<String, Long> out = new HashMap<>();
        if (raw == null) return out;
        for (var e : raw.entrySet()) {
            Object v = e.getValue();
            out.put(e.getKey(), v instanceof Number n ? n.longValue() : 0L);
        }
        return out;
    }
}
