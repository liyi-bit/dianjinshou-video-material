package com.reels.module.ai.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.module.ai.entity.AiParseTask;
import com.reels.module.ai.entity.AiParseTaskListRow;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * ai_parse_task 读写路径。
 *
 * <p>状态机:{@code pending → running → completed | failed | cancelled}。
 * Worker 消费时 {@link #markRunning} → 管线跑完 {@link #markCompleted} 或 {@link #markFailed}。
 * SELECT 会被 TenantSqlRewriter 追加 org_id/workspace_id 条件,F5 守。</p>
 */
@Mapper
public interface AiParseTaskMapper {

    @Insert("""
            INSERT INTO ai_parse_task
                (task_id, org_id, workspace_id, asset_id, level, engine, status, priority, result_summary, user_id)
            VALUES
                (#{taskId}, #{orgId}, #{workspaceId}, #{assetId},
                 #{level}, #{engine}, COALESCE(#{status}, 'pending'), COALESCE(#{priority}, 5),
                 #{resultSummary}, #{userId})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(AiParseTask task);

    @Select("""
            SELECT id, task_id, org_id, workspace_id, asset_id,
                   level, engine, status, priority, error_message, result_summary,
                   script_id, user_id,
                   started_at, finished_at, created_at, updated_at
              FROM ai_parse_task
             WHERE task_id = #{taskId}
             LIMIT 1
            """)
    AiParseTask findByTaskId(@Param("taskId") String taskId);

    @Update("""
            UPDATE ai_parse_task
               SET status = 'running',
                   started_at = COALESCE(started_at, NOW()),
                   progress = 0,
                   progress_message = '准备中…',
                   updated_at = NOW()
             WHERE task_id = #{taskId}
               AND status IN ('pending', 'running')
            """)
    int markRunning(@Param("taskId") String taskId);

    @Update("""
            UPDATE ai_parse_task
               SET progress = #{progress},
                   progress_message = #{message},
                   updated_at = NOW()
             WHERE task_id = #{taskId}
            """)
    int updateProgress(@Param("taskId") String taskId,
                       @Param("progress") int progress,
                       @Param("message") String message);

    @Update("""
            UPDATE ai_parse_task
               SET status = 'completed',
                   result_summary = #{summary},
                   finished_at = NOW(),
                   updated_at = NOW()
             WHERE task_id = #{taskId}
            """)
    int markCompleted(@Param("taskId") String taskId,
                      @Param("summary") String summary);

    @Update("""
            UPDATE ai_parse_task
               SET status = 'failed',
                   error_message = #{errorMessage},
                   finished_at = NOW(),
                   updated_at = NOW()
             WHERE task_id = #{taskId}
            """)
    int markFailed(@Param("taskId") String taskId,
                   @Param("errorMessage") String errorMessage);

    /**
     * M1-019 · 单条 AI 手动触发幂等检查。
     *
     * <p>只统计 level IN ('P1','P2') 的 pending/running 任务。
     * P0 是上传后自动跑的 ffprobe 探测,即使 Worker 未启动 P0 task 也会长期停在 pending,
     * 若把它算作"running"就会永远阻塞用户触发 P1/P2。</p>
     *
     * <p>调用方已经通过 {@code AssetMapper.findIdInTenant} 做过租户校验,这里按 asset_id 直查。</p>
     */
    @Select("""
            SELECT COUNT(*) FROM ai_parse_task
             WHERE asset_id = #{assetId}
               AND level IN ('P1','P2')
               AND status IN ('pending','running')
            """)
    int countActiveByAssetId(@Param("assetId") Long assetId);

    /** P1/P2 分级幂等守卫：同 asset + 同 level 不能重复排队。 */
    @Select("""
            SELECT COUNT(*) FROM ai_parse_task
             WHERE asset_id = #{assetId}
               AND level    = #{level}
               AND status IN ('pending','running')
            """)
    int countActiveByAssetIdAndLevel(@Param("assetId") Long assetId,
                                     @Param("level")   String level);

    /**
     * M2-Sprint3(F2 qa→be)· AI 任务队列查询 API 用。
     * 按 workspace 列出 ai_parse_task(自动 TenantSqlRewriter 注入 org+ws 条件),
     * 可按 status 数组过滤(null 或空视为"不过滤")。
     * JOIN asset 拿 title / thumbnail_url 填 list item。
     */
    @TenantScoped(table = "t", force = true)
    @Select("<script>" +
            "SELECT t.id, t.task_id, t.org_id, t.workspace_id, t.asset_id, " +
            "       t.level, t.engine, t.status, t.priority, t.error_message, t.result_summary, " +
            "       t.script_id, " +
            "       t.progress, t.progress_message, " +
            "       t.started_at, t.finished_at, t.created_at, t.updated_at, " +
            "       a.title AS asset_name, a.thumbnail_url AS asset_thumbnail_url, " +
            "       a.format AS asset_format, a.duration AS asset_duration, " +
            "       a.resolution AS asset_resolution, a.file_size AS asset_file_size, " +
            "       a.source_url AS asset_source_url " +
            "  FROM ai_parse_task t " +
            "  LEFT JOIN asset a ON a.id = t.asset_id " +
            " <where>" +
            "   <if test='statuses != null and statuses.size() > 0'>" +
            "     AND t.status IN " +
            "     <foreach collection='statuses' item='s' open='(' separator=',' close=')'>" +
            "       #{s}" +
            "     </foreach>" +
            "   </if>" +
            "   <if test='levels != null and levels.size() > 0'>" +
            "     AND t.level IN " +
            "     <foreach collection='levels' item='lv' open='(' separator=',' close=')'>" +
            "       #{lv}" +
            "     </foreach>" +
            "   </if>" +
            " </where>" +
            " ORDER BY t.created_at DESC " +
            " LIMIT #{limit} OFFSET #{offset}" +
            "</script>")
    List<AiParseTaskListRow> listByWorkspace(@Param("statuses") List<String> statuses,
                                             @Param("levels") List<String> levels,
                                             @Param("offset") int offset,
                                             @Param("limit") int limit);

    @TenantScoped(table = "t", force = true)
    @Select("<script>" +
            "SELECT COUNT(*) FROM ai_parse_task t " +
            " <where>" +
            "   <if test='statuses != null and statuses.size() > 0'>" +
            "     AND t.status IN " +
            "     <foreach collection='statuses' item='s' open='(' separator=',' close=')'>" +
            "       #{s}" +
            "     </foreach>" +
            "   </if>" +
            "   <if test='levels != null and levels.size() > 0'>" +
            "     AND t.level IN " +
            "     <foreach collection='levels' item='lv' open='(' separator=',' close=')'>" +
            "       #{lv}" +
            "     </foreach>" +
            "   </if>" +
            " </where>" +
            "</script>")
    long countByWorkspace(@Param("statuses") List<String> statuses,
                          @Param("levels") List<String> levels);

    /**
     * 删除未完成的解析任务（pending/failed 可删，running 不可删）。
     *
     * <p><b>BE-001 修复</b>:TenantSqlRewriter 当前仅改写 SELECT,DELETE 必须在 SQL 里显式
     * 拼 org_id/workspace_id 条件。否则任意已登录用户可传入他人 taskId 跨租户删除。
     * 传入的 orgId/workspaceId 应由 service 层从 TenantContext 获取,不允许由请求体直传。</p>
     *
     * <p>返回删除行数(0 = 任务不存在、不在租户内或状态不允许删除)。</p>
     */
    @Delete("""
            DELETE FROM ai_parse_task
             WHERE task_id = #{taskId}
               AND org_id = #{orgId}
               AND workspace_id = #{workspaceId}
               AND status IN ('pending', 'failed', 'completed', 'cancelled')
            """)
    int deleteByTaskId(@Param("taskId") String taskId,
                       @Param("orgId") Long orgId,
                       @Param("workspaceId") Long workspaceId);

    /**
     * 标记任务为已取消。pending/running → cancelled。
     *
     * <p><b>BE-001 修复</b>:同 deleteByTaskId,UPDATE 需显式租户过滤。</p>
     */
    @Update("""
            UPDATE ai_parse_task
               SET status = 'cancelled',
                   finished_at = COALESCE(finished_at, NOW()),
                   updated_at = NOW()
             WHERE task_id = #{taskId}
               AND org_id = #{orgId}
               AND workspace_id = #{workspaceId}
               AND status IN ('pending', 'running')
            """)
    int markCancelled(@Param("taskId") String taskId,
                      @Param("orgId") Long orgId,
                      @Param("workspaceId") Long workspaceId);

    /** SCRIPT_GEN 任务完成后写入生成的 script.id。 */
    @Update("UPDATE ai_parse_task SET script_id = #{scriptId}, updated_at = NOW() WHERE id = #{id}")
    void updateScriptId(@Param("id") Long id, @Param("scriptId") Long scriptId);

    /**
     * 批量删除已结束的任务(completed / cancelled / failed)。
     * 租户隔离由 TenantSqlRewriter 自动追加。
     */
    @TenantScoped(table = "ai_parse_task", force = true)
    @Delete("DELETE FROM ai_parse_task WHERE status IN ('completed', 'cancelled', 'failed')")
    int deleteCompletedAndCancelled();

    /**
     * P3.6 救援:扫描所有租户里 pending 时间 > N 秒的任务(用于 Worker 周期性重新入队
     * 修复因竞态被 ack drop 的卡死任务)。系统级别,不走 TenantSqlRewriter。
     */
    @Select("""
            SELECT id, task_id, org_id, workspace_id, asset_id,
                   level, engine, status, priority, error_message, result_summary,
                   user_id, started_at, finished_at, created_at, updated_at
              FROM ai_parse_task
             WHERE status = 'pending'
               AND created_at < NOW() - (#{seconds} || ' seconds')::interval
             ORDER BY created_at
             LIMIT 50
            """)
    List<AiParseTask> findStuckPending(@Param("seconds") int seconds);

    /**
     * 启动时清理：将所有 running 任务重置为 failed。
     * 服务重启时 running 任务必然已中断，系统级操作，不走租户过滤。
     */
    @Update("""
            UPDATE ai_parse_task
               SET status        = 'failed',
                   error_message = '服务重启，任务中断',
                   finished_at   = COALESCE(finished_at, NOW()),
                   updated_at    = NOW()
             WHERE status = 'running'
            """)
    int resetRunningToFailed();

    /**
     * 定时清理：将 pending/running 且 updated_at 超过 N 小时的任务重置为 failed。
     */
    @Update("""
            UPDATE ai_parse_task
               SET status        = 'failed',
                   error_message = '任务超时，已自动清理',
                   finished_at   = COALESCE(finished_at, NOW()),
                   updated_at    = NOW()
             WHERE status IN ('pending', 'running')
               AND updated_at < NOW() - (#{hours} || ' hours')::INTERVAL
            """)
    int resetStaleToFailed(@Param("hours") int hours);

    /** 全局统计总行数（超管调用，跳过租户过滤）。 */
    @Select("SELECT COUNT(*) FROM ai_parse_task")
    long countAll();

    /** 全局删除超过 N 天且非活跃的旧任务（超管调用，跳过租户过滤）。 */
    @Delete("""
            DELETE FROM ai_parse_task
             WHERE created_at < NOW() - (#{days} || ' days')::INTERVAL
               AND status NOT IN ('pending', 'running')
            """)
    int deleteOlderThan(@Param("days") int days);
}
