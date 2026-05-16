package com.reels.module.dashboard.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.module.dashboard.entity.TodoItemRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * M1-018 仪表盘 mapper · 24 方法(scope=workspace + scope=org 双套)。
 *
 * 策略:
 * - workspace 版走 @TenantScoped(table=真表名),拦截器自动追加 org_id + workspace_id
 * - org 版不走拦截器,手写 WHERE org_id = ?
 * - trend 的 6 方法全部不走拦截器,手写条件(generate_series + CTE 让 jsqlparser 改写有风险)
 * - todos 只做 workspace 版(永远 workspace 级)
 */
@Mapper
public interface DashboardMapper {

    // ==================================================================
    // [1] asset KPI · 3 指标 × 2 scope = 6 方法
    // ==================================================================

    @TenantScoped(table = "asset", force = true)
    @Select("SELECT COUNT(*) FROM asset WHERE is_deleted = false")
    long assetTotal();

    @Select("SELECT COUNT(*) FROM asset WHERE is_deleted = false AND org_id = #{orgId}")
    long assetTotalOrg(@Param("orgId") Long orgId);

    @TenantScoped(table = "asset", force = true)
    @Select("SELECT COUNT(*) FROM asset " +
            " WHERE is_deleted = false " +
            "   AND created_at >= date_trunc('day', NOW())")
    long assetAddedToday();

    @Select("SELECT COUNT(*) FROM asset " +
            " WHERE is_deleted = false " +
            "   AND org_id = #{orgId} " +
            "   AND created_at >= date_trunc('day', NOW())")
    long assetAddedTodayOrg(@Param("orgId") Long orgId);

    @TenantScoped(table = "asset", force = true)
    @Select("SELECT COUNT(*) FROM asset " +
            " WHERE is_deleted = false AND review_status = 'not_analyzed'")
    long assetPendingReview();

    @Select("SELECT COUNT(*) FROM asset " +
            " WHERE is_deleted = false " +
            "   AND org_id = #{orgId} " +
            "   AND review_status = 'not_analyzed'")
    long assetPendingReviewOrg(@Param("orgId") Long orgId);

    // ==================================================================
    // [2] ai KPI · GROUP BY 聚合 + todayTriggered · 4 方法
    // ==================================================================

    /** 一条 SQL 聚合 totalAnalyzed + p0/p1/p2 · PG FILTER 子句 */
    @TenantScoped(table = "asset", force = true)
    @Select("SELECT " +
            "  COUNT(*) FILTER (WHERE analysis_status = 'done') AS \"totalAnalyzed\", " +
            "  COUNT(*) FILTER (WHERE analysis_level = 'P0')    AS \"p0Count\", " +
            "  COUNT(*) FILTER (WHERE analysis_level = 'P1')    AS \"p1Count\", " +
            "  COUNT(*) FILTER (WHERE analysis_level = 'P2')    AS \"p2Count\" " +
            "  FROM asset WHERE is_deleted = false")
    Map<String, Object> aiAssetStats();

    @Select("SELECT " +
            "  COUNT(*) FILTER (WHERE analysis_status = 'done') AS \"totalAnalyzed\", " +
            "  COUNT(*) FILTER (WHERE analysis_level = 'P0')    AS \"p0Count\", " +
            "  COUNT(*) FILTER (WHERE analysis_level = 'P1')    AS \"p1Count\", " +
            "  COUNT(*) FILTER (WHERE analysis_level = 'P2')    AS \"p2Count\" " +
            "  FROM asset WHERE is_deleted = false AND org_id = #{orgId}")
    Map<String, Object> aiAssetStatsOrg(@Param("orgId") Long orgId);

    @TenantScoped(table = "ai_parse_task", force = true)
    @Select("SELECT COUNT(*) FROM ai_parse_task " +
            " WHERE level IN ('P1', 'P2') " +
            "   AND created_at >= date_trunc('day', NOW())")
    long aiTodayTriggered();

    @Select("SELECT COUNT(*) FROM ai_parse_task " +
            " WHERE level IN ('P1', 'P2') " +
            "   AND org_id = #{orgId} " +
            "   AND created_at >= date_trunc('day', NOW())")
    long aiTodayTriggeredOrg(@Param("orgId") Long orgId);

    // ==================================================================
    // [3] storage KPI · SUM + COUNT 合并 · 2 方法
    // ==================================================================

    @TenantScoped(table = "asset", force = true)
    @Select("SELECT " +
            "  COALESCE(SUM(file_size), 0) AS \"totalBytes\", " +
            "  COUNT(*) AS \"fileCount\" " +
            "  FROM asset WHERE is_deleted = false")
    Map<String, Object> storageStats();

    @Select("SELECT " +
            "  COALESCE(SUM(file_size), 0) AS \"totalBytes\", " +
            "  COUNT(*) AS \"fileCount\" " +
            "  FROM asset WHERE is_deleted = false AND org_id = #{orgId}")
    Map<String, Object> storageStatsOrg(@Param("orgId") Long orgId);

    // ==================================================================
    // [4] team KPI · memberCount + activeToday · 4 方法
    // ==================================================================

    @TenantScoped(table = "user_workspace_role", force = true)
    @Select("SELECT COUNT(*) FROM user_workspace_role")
    long teamMemberCount();

    /** org 级 · DISTINCT user_id 防跨 workspace 重复 */
    @Select("SELECT COUNT(DISTINCT user_id) FROM user_workspace_role WHERE org_id = #{orgId}")
    long teamMemberCountOrg(@Param("orgId") Long orgId);

    @TenantScoped(table = "user_workspace_role", force = true)
    @Select("SELECT COUNT(*) FROM user_workspace_role " +
            " WHERE last_accessed_at >= date_trunc('day', NOW())")
    long teamActiveToday();

    @Select("SELECT COUNT(DISTINCT user_id) FROM user_workspace_role " +
            " WHERE org_id = #{orgId} " +
            "   AND last_accessed_at >= date_trunc('day', NOW())")
    long teamActiveTodayOrg(@Param("orgId") Long orgId);

    // ==================================================================
    // [5] trend · 3 metric × 2 scope = 6 方法 · 全部手写
    // ==================================================================

    @Select("WITH series AS (" +
            "  SELECT generate_series(" +
            "    date_trunc('day', NOW() - (#{days}::int - 1) * INTERVAL '1 day'), " +
            "    date_trunc('day', NOW()), " +
            "    INTERVAL '1 day' " +
            "  ) AS ts " +
            ") " +
            "SELECT s.ts, COALESCE(COUNT(a.id), 0)::bigint AS value " +
            "  FROM series s " +
            "  LEFT JOIN asset a ON a.org_id = #{orgId} AND a.workspace_id = #{workspaceId} " +
            "       AND a.is_deleted = false " +
            "       AND date_trunc('day', a.created_at) = s.ts " +
            " GROUP BY s.ts " +
            " ORDER BY s.ts")
    List<Map<String, Object>> trendAssetAdded(@Param("orgId") Long orgId,
                                              @Param("workspaceId") Long workspaceId,
                                              @Param("days") int days);

    @Select("WITH series AS (" +
            "  SELECT generate_series(" +
            "    date_trunc('day', NOW() - (#{days}::int - 1) * INTERVAL '1 day'), " +
            "    date_trunc('day', NOW()), " +
            "    INTERVAL '1 day' " +
            "  ) AS ts " +
            ") " +
            "SELECT s.ts, COALESCE(COUNT(a.id), 0)::bigint AS value " +
            "  FROM series s " +
            "  LEFT JOIN asset a ON a.org_id = #{orgId} " +
            "       AND a.is_deleted = false " +
            "       AND date_trunc('day', a.created_at) = s.ts " +
            " GROUP BY s.ts ORDER BY s.ts")
    List<Map<String, Object>> trendAssetAddedOrg(@Param("orgId") Long orgId,
                                                  @Param("days") int days);

    @Select("WITH series AS (" +
            "  SELECT generate_series(" +
            "    date_trunc('day', NOW() - (#{days}::int - 1) * INTERVAL '1 day'), " +
            "    date_trunc('day', NOW()), " +
            "    INTERVAL '1 day' " +
            "  ) AS ts " +
            ") " +
            "SELECT s.ts, COALESCE(COUNT(a.id), 0)::bigint AS value " +
            "  FROM series s " +
            "  LEFT JOIN asset a ON a.org_id = #{orgId} AND a.workspace_id = #{workspaceId} " +
            "       AND a.is_deleted = false AND a.analysis_status = 'done' " +
            "       AND date_trunc('day', a.updated_at) = s.ts " +
            " GROUP BY s.ts ORDER BY s.ts")
    List<Map<String, Object>> trendAiAnalyzed(@Param("orgId") Long orgId,
                                              @Param("workspaceId") Long workspaceId,
                                              @Param("days") int days);

    @Select("WITH series AS (" +
            "  SELECT generate_series(" +
            "    date_trunc('day', NOW() - (#{days}::int - 1) * INTERVAL '1 day'), " +
            "    date_trunc('day', NOW()), " +
            "    INTERVAL '1 day' " +
            "  ) AS ts " +
            ") " +
            "SELECT s.ts, COALESCE(COUNT(a.id), 0)::bigint AS value " +
            "  FROM series s " +
            "  LEFT JOIN asset a ON a.org_id = #{orgId} " +
            "       AND a.is_deleted = false AND a.analysis_status = 'done' " +
            "       AND date_trunc('day', a.updated_at) = s.ts " +
            " GROUP BY s.ts ORDER BY s.ts")
    List<Map<String, Object>> trendAiAnalyzedOrg(@Param("orgId") Long orgId,
                                                  @Param("days") int days);

    /** storage.bytes · 前缀和 correlated subquery */
    @Select("WITH series AS (" +
            "  SELECT generate_series(" +
            "    date_trunc('day', NOW() - (#{days}::int - 1) * INTERVAL '1 day'), " +
            "    date_trunc('day', NOW()), " +
            "    INTERVAL '1 day' " +
            "  ) AS ts " +
            ") " +
            "SELECT s.ts, " +
            "  COALESCE((SELECT SUM(a.file_size) FROM asset a " +
            "             WHERE a.org_id = #{orgId} AND a.workspace_id = #{workspaceId} " +
            "               AND a.is_deleted = false " +
            "               AND a.created_at < s.ts + INTERVAL '1 day'), 0)::bigint AS value " +
            "  FROM series s " +
            " ORDER BY s.ts")
    List<Map<String, Object>> trendStorageBytes(@Param("orgId") Long orgId,
                                                 @Param("workspaceId") Long workspaceId,
                                                 @Param("days") int days);

    @Select("WITH series AS (" +
            "  SELECT generate_series(" +
            "    date_trunc('day', NOW() - (#{days}::int - 1) * INTERVAL '1 day'), " +
            "    date_trunc('day', NOW()), " +
            "    INTERVAL '1 day' " +
            "  ) AS ts " +
            ") " +
            "SELECT s.ts, " +
            "  COALESCE((SELECT SUM(a.file_size) FROM asset a " +
            "             WHERE a.org_id = #{orgId} " +
            "               AND a.is_deleted = false " +
            "               AND a.created_at < s.ts + INTERVAL '1 day'), 0)::bigint AS value " +
            "  FROM series s " +
            " ORDER BY s.ts")
    List<Map<String, Object>> trendStorageBytesOrg(@Param("orgId") Long orgId,
                                                    @Param("days") int days);

    // ==================================================================
    // [5b] script KPI · M2 · 2 方法
    // ==================================================================

    @TenantScoped(table = "script", force = true)
    @Select("SELECT " +
            "  COUNT(*) AS \"total\", " +
            "  COUNT(*) FILTER (WHERE status = 'draft') AS \"drafts\", " +
            "  COUNT(*) FILTER (WHERE status IN ('pending_review','in_review')) AS \"submitted\" " +
            "  FROM script WHERE is_deleted = FALSE")
    Map<String, Object> scriptKpiStats();

    @Select("SELECT " +
            "  COUNT(*) AS \"total\", " +
            "  COUNT(*) FILTER (WHERE status = 'draft') AS \"drafts\", " +
            "  COUNT(*) FILTER (WHERE status IN ('pending_review','in_review')) AS \"submitted\" " +
            "  FROM script WHERE is_deleted = FALSE AND org_id = #{orgId}")
    Map<String, Object> scriptKpiStatsOrg(@Param("orgId") Long orgId);

    // ==================================================================
    // [5c] review KPI · M2 · 2 方法
    // ==================================================================

    @TenantScoped(table = "review", force = true)
    @Select("SELECT " +
            "  COUNT(*) FILTER (WHERE status IN ('pending','in_review')) AS \"pending\", " +
            "  COUNT(*) FILTER (WHERE status IN ('approved','conditional')) AS \"approved\", " +
            "  COUNT(*) FILTER (WHERE status = 'rejected') AS \"rejected\" " +
            "  FROM review WHERE is_deleted = FALSE")
    Map<String, Object> reviewKpiStats();

    @Select("SELECT " +
            "  COUNT(*) FILTER (WHERE status IN ('pending','in_review')) AS \"pending\", " +
            "  COUNT(*) FILTER (WHERE status IN ('approved','conditional')) AS \"approved\", " +
            "  COUNT(*) FILTER (WHERE status = 'rejected') AS \"rejected\" " +
            "  FROM review WHERE is_deleted = FALSE AND org_id = #{orgId}")
    Map<String, Object> reviewKpiStatsOrg(@Param("orgId") Long orgId);

    // ==================================================================
    // [6] todos · 2 类 · 只 workspace 级 · 2 方法
    // ==================================================================

    @TenantScoped(table = "ai_parse_task", force = true)
    @Select("SELECT ai_parse_task.task_id AS task_id, ai_parse_task.asset_id AS asset_db_id, " +
            "       a.title AS asset_title, ai_parse_task.error_message AS error_message, " +
            "       ai_parse_task.created_at AS created_at " +
            "  FROM ai_parse_task " +
            "  INNER JOIN asset a ON a.id = ai_parse_task.asset_id " +
            " WHERE ai_parse_task.status = 'failed' " +
            " ORDER BY ai_parse_task.created_at DESC " +
            " LIMIT #{limit}")
    List<TodoItemRow> todoAiTaskFailed(@Param("limit") int limit);

    @TenantScoped(table = "asset", force = true)
    @Select("SELECT NULL AS task_id, id AS asset_db_id, title AS asset_title, " +
            "       NULL AS error_message, created_at AS created_at " +
            "  FROM asset " +
            " WHERE is_deleted = false AND review_status = 'not_analyzed' " +
            " ORDER BY created_at DESC " +
            " LIMIT #{limit}")
    List<TodoItemRow> todoAssetPendingReview(@Param("limit") int limit);
}
