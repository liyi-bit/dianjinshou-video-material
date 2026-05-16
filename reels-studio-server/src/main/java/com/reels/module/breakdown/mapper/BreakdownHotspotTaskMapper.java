package com.reels.module.breakdown.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.module.breakdown.entity.BreakdownHotspotTask;
import com.reels.module.breakdown.entity.BreakdownHotspotTaskListRow;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface BreakdownHotspotTaskMapper {

    @Insert("""
            INSERT INTO breakdown_hotspot_task
                (task_id, asset_id, org_id, workspace_id, status, progress, progress_message,
                 range_start_ms, range_end_ms, created_by)
            VALUES
                (#{taskId}, #{assetId}, #{orgId}, #{workspaceId},
                 'pending', 0, '排队中…',
                 #{rangeStartMs}, #{rangeEndMs}, #{createdBy})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(BreakdownHotspotTask task);

    @TenantScoped(table = "breakdown_hotspot_task")
    @Select("""
            SELECT id, task_id, asset_id, org_id, workspace_id,
                   status, progress, progress_message, error_message,
                   range_start_ms, range_end_ms,
                   created_by, started_at, finished_at, created_at, updated_at
              FROM breakdown_hotspot_task
             WHERE task_id = #{taskId}
             LIMIT 1
            """)
    @Results({
            @Result(column = "task_id", property = "taskId"),
            @Result(column = "asset_id", property = "assetId"),
            @Result(column = "org_id", property = "orgId"),
            @Result(column = "workspace_id", property = "workspaceId"),
            @Result(column = "progress_message", property = "progressMessage"),
            @Result(column = "error_message", property = "errorMessage"),
            @Result(column = "range_start_ms", property = "rangeStartMs"),
            @Result(column = "range_end_ms", property = "rangeEndMs"),
            @Result(column = "created_by", property = "createdBy"),
            @Result(column = "started_at", property = "startedAt"),
            @Result(column = "finished_at", property = "finishedAt"),
            @Result(column = "created_at", property = "createdAt"),
            @Result(column = "updated_at", property = "updatedAt"),
    })
    BreakdownHotspotTask findByTaskId(@Param("taskId") String taskId);

    /** 系统线程调用,不走租户过滤(后台 worker 场景)。 */
    @Select("""
            SELECT id, task_id, asset_id, org_id, workspace_id,
                   status, progress, progress_message, error_message,
                   range_start_ms, range_end_ms,
                   created_by, started_at, finished_at, created_at, updated_at
              FROM breakdown_hotspot_task
             WHERE task_id = #{taskId}
             LIMIT 1
            """)
    @Results({
            @Result(column = "task_id", property = "taskId"),
            @Result(column = "asset_id", property = "assetId"),
            @Result(column = "org_id", property = "orgId"),
            @Result(column = "workspace_id", property = "workspaceId"),
            @Result(column = "progress_message", property = "progressMessage"),
            @Result(column = "error_message", property = "errorMessage"),
            @Result(column = "range_start_ms", property = "rangeStartMs"),
            @Result(column = "range_end_ms", property = "rangeEndMs"),
            @Result(column = "created_by", property = "createdBy"),
            @Result(column = "started_at", property = "startedAt"),
            @Result(column = "finished_at", property = "finishedAt"),
            @Result(column = "created_at", property = "createdAt"),
            @Result(column = "updated_at", property = "updatedAt"),
    })
    BreakdownHotspotTask findByTaskIdSystem(@Param("taskId") String taskId);

    @Update("""
            UPDATE breakdown_hotspot_task
               SET status = 'running',
                   started_at = COALESCE(started_at, NOW()),
                   progress = #{progress},
                   progress_message = #{message},
                   updated_at = NOW()
             WHERE task_id = #{taskId}
            """)
    int markRunning(@Param("taskId") String taskId,
                    @Param("progress") int progress,
                    @Param("message") String message);

    @Update("""
            UPDATE breakdown_hotspot_task
               SET progress = #{progress},
                   progress_message = #{message},
                   updated_at = NOW()
             WHERE task_id = #{taskId}
            """)
    int updateProgress(@Param("taskId") String taskId,
                       @Param("progress") int progress,
                       @Param("message") String message);

    @Update("""
            UPDATE breakdown_hotspot_task
               SET status = 'completed',
                   progress = 100,
                   progress_message = #{message},
                   finished_at = NOW(),
                   updated_at = NOW()
             WHERE task_id = #{taskId}
            """)
    int markCompleted(@Param("taskId") String taskId,
                      @Param("message") String message);

    @Update("""
            UPDATE breakdown_hotspot_task
               SET status = 'failed',
                   error_message = #{errorMessage},
                   finished_at = NOW(),
                   updated_at = NOW()
             WHERE task_id = #{taskId}
            """)
    int markFailed(@Param("taskId") String taskId,
                   @Param("errorMessage") String errorMessage);

    @TenantScoped(table = "breakdown_hotspot_task")
    @Select("""
            SELECT task_id FROM breakdown_hotspot_task
             WHERE asset_id = #{assetId}
               AND status IN ('pending', 'running')
             LIMIT 1
            """)
    String findActiveByAssetId(@Param("assetId") Long assetId);

    /**
     * 状态恢复用 —— 返回某条素材最近一次任务(无论状态),供刷新页面后仍能看到 failed 态。
     * 优先取 pending/running,否则回退到 completed/failed 中最新一条。
     */
    @TenantScoped(table = "breakdown_hotspot_task")
    @Select("""
            SELECT id, task_id, asset_id, org_id, workspace_id,
                   status, progress, progress_message, error_message,
                   range_start_ms, range_end_ms,
                   created_by, started_at, finished_at, created_at, updated_at
              FROM breakdown_hotspot_task
             WHERE asset_id = #{assetId}
             ORDER BY
                 CASE status WHEN 'running' THEN 0 WHEN 'pending' THEN 1 ELSE 2 END,
                 created_at DESC
             LIMIT 1
            """)
    @Results({
            @Result(column = "task_id", property = "taskId"),
            @Result(column = "asset_id", property = "assetId"),
            @Result(column = "org_id", property = "orgId"),
            @Result(column = "workspace_id", property = "workspaceId"),
            @Result(column = "progress_message", property = "progressMessage"),
            @Result(column = "error_message", property = "errorMessage"),
            @Result(column = "range_start_ms", property = "rangeStartMs"),
            @Result(column = "range_end_ms", property = "rangeEndMs"),
            @Result(column = "created_by", property = "createdBy"),
            @Result(column = "started_at", property = "startedAt"),
            @Result(column = "finished_at", property = "finishedAt"),
            @Result(column = "created_at", property = "createdAt"),
            @Result(column = "updated_at", property = "updatedAt"),
    })
    BreakdownHotspotTask findLatestByAssetId(@Param("assetId") Long assetId);

    /**
     * V28 · 任务中心列表查询。JOIN asset 拿 name/thumbnail。statuses 为空表示活跃集(默认排除 completed)。
     */
    @TenantScoped(table = "t")
    @Select("""
            <script>
            SELECT t.id, t.task_id, t.asset_id,
                   a.title AS asset_name, a.thumbnail_url AS asset_thumbnail_url,
                   a.format AS format, a.duration AS duration, a.resolution AS resolution,
                   a.file_size AS file_size,
                   t.status, t.progress, t.progress_message, t.error_message,
                   t.range_start_ms, t.range_end_ms,
                   t.started_at, t.finished_at, t.created_at
              FROM breakdown_hotspot_task t
              LEFT JOIN asset a ON a.id = t.asset_id
             <where>
                 <if test="statuses != null and statuses.size() > 0">
                     t.status IN
                     <foreach item="s" collection="statuses" open="(" separator="," close=")">#{s}</foreach>
                 </if>
             </where>
             ORDER BY t.created_at DESC
             LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    @Results({
            @Result(column = "task_id", property = "taskId"),
            @Result(column = "asset_id", property = "assetId"),
            @Result(column = "asset_name", property = "assetName"),
            @Result(column = "asset_thumbnail_url", property = "assetThumbnailUrl"),
            @Result(column = "format", property = "format"),
            @Result(column = "duration", property = "duration"),
            @Result(column = "resolution", property = "resolution"),
            @Result(column = "file_size", property = "fileSize"),
            @Result(column = "progress_message", property = "progressMessage"),
            @Result(column = "error_message", property = "errorMessage"),
            @Result(column = "range_start_ms", property = "rangeStartMs"),
            @Result(column = "range_end_ms", property = "rangeEndMs"),
            @Result(column = "started_at", property = "startedAt"),
            @Result(column = "finished_at", property = "finishedAt"),
            @Result(column = "created_at", property = "createdAt"),
    })
    List<BreakdownHotspotTaskListRow> listByWorkspace(@Param("statuses") List<String> statuses,
                                                      @Param("offset") int offset,
                                                      @Param("limit") int limit);

    @TenantScoped(table = "t")
    @Select("""
            <script>
            SELECT COUNT(*)
              FROM breakdown_hotspot_task t
             <where>
                 <if test="statuses != null and statuses.size() > 0">
                     t.status IN
                     <foreach item="s" collection="statuses" open="(" separator="," close=")">#{s}</foreach>
                 </if>
             </where>
            </script>
            """)
    long countByWorkspace(@Param("statuses") List<String> statuses);

    /** V28 · 删除任务记录(running 不允许由 Service 层校验)。 */
    @TenantScoped(table = "breakdown_hotspot_task")
    @Delete("DELETE FROM breakdown_hotspot_task WHERE task_id = #{taskId}")
    int deleteByTaskId(@Param("taskId") String taskId);

    /** 批量删除已结束的爆款任务(completed / cancelled / failed),租户隔离由 TenantSqlRewriter 注入。 */
    @TenantScoped(table = "breakdown_hotspot_task", force = true)
    @Delete("DELETE FROM breakdown_hotspot_task WHERE status IN ('completed', 'cancelled', 'failed')")
    int deleteFinished();

    /** 全局统计总行数（超管调用，跳过租户过滤）。 */
    @Select("SELECT COUNT(*) FROM breakdown_hotspot_task")
    long countAll();

    /** 全局删除超过 N 天且非活跃的旧任务（超管调用，跳过租户过滤）。 */
    @Delete("""
            DELETE FROM breakdown_hotspot_task
             WHERE created_at < NOW() - (#{days} || ' days')::INTERVAL
               AND status NOT IN ('pending', 'running')
            """)
    int deleteOlderThan(@Param("days") int days);
}
