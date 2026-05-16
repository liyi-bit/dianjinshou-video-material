package com.reels.module.asset.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.module.asset.entity.AssetDetailRow;
import com.reels.module.asset.entity.AssetListRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.util.List;

@Mapper
public interface AssetMapper {

    /**
     * A3 素材列表查询。动态 SQL 走 XML,走 TenantScoped 注入双字段过滤。
     */
    @TenantScoped(table = "asset", force = true)
    List<AssetListRow> listByQuery(@Param("libraryId") Long libraryId,
                                   @Param("folderPath") String folderPath,
                                   @Param("tagArray") String[] tagArray,
                                   @Param("ratingMin") BigDecimal ratingMin,
                                   @Param("reviewStatuses") String[] reviewStatuses,
                                   @Param("untaggedOnly") boolean untaggedOnly,
                                   @Param("recentDays") Integer recentDays,
                                   @Param("keyword") String keyword,
                                   @Param("showDeleted") boolean showDeleted,
                                   @Param("sortColumn") String sortColumn,
                                   @Param("sortDir") String sortDir,
                                   @Param("offset") int offset,
                                   @Param("limit") int limit);

    @TenantScoped(table = "asset", force = true)
    long countByQuery(@Param("libraryId") Long libraryId,
                      @Param("folderPath") String folderPath,
                      @Param("tagArray") String[] tagArray,
                      @Param("ratingMin") BigDecimal ratingMin,
                      @Param("reviewStatuses") String[] reviewStatuses,
                      @Param("untaggedOnly") boolean untaggedOnly,
                      @Param("recentDays") Integer recentDays,
                      @Param("keyword") String keyword,
                      @Param("showDeleted") boolean showDeleted);

    /**
     * 快捷筛选各项计数。一条 SQL 聚合 7 个 FILTER,避免多次 round-trip。
     */
    @TenantScoped(table = "asset", force = true)
    com.reels.module.asset.dto.FilterCountsDTO countByFilters(@Param("libraryId") Long libraryId);

    /**
     * GET /api/v1/assets/{id} 详情查询。LEFT JOIN folder + user_account。
     * TenantSqlInterceptor 自动追加 asset.org_id / asset.workspace_id 双字段过滤,
     * 跨租户访问会被改写成空集 → service 抛 ASSET_NOT_FOUND(404005)。
     */
    @TenantScoped(table = "asset", force = true)
    AssetDetailRow findDetailById(@Param("id") Long id);

    /** 更新素材的 tags 数组 */
    @Update("UPDATE asset SET tags = #{tags,jdbcType=ARRAY,typeHandler=com.reels.common.typehandler.StringArrayTypeHandler}, updated_at = NOW() WHERE id = #{id}")
    int updateTags(@Param("id") Long id,
                   @Param("tags") String[] tags);

    /** 给素材追加标签(PostgreSQL 数组合并去重) */
    @Update("UPDATE asset SET tags = ARRAY(SELECT DISTINCT unnest(tags || #{tags,jdbcType=ARRAY,typeHandler=com.reels.common.typehandler.StringArrayTypeHandler})), updated_at = NOW() WHERE id = #{id}")
    int appendTags(@Param("id") Long id,
                   @Param("tags") String[] tags);

    /** 查素材当前标签(轻量查询) */
    @TenantScoped(table = "asset", force = true)
    @Select("SELECT tags FROM asset WHERE id = #{id} AND is_deleted = FALSE")
    String[] findTagsById(@Param("id") Long id);

    /**
     * M1-019 · 批量 AI 手动触发的轻量 id 过滤。TenantSqlInterceptor 自动追加
     * org_id/workspace_id 条件,跨租户 id 会被过滤掉,用来计算 skipped。
     */
    @TenantScoped(table = "asset", force = true)
    @Select("""
            <script>
            SELECT id FROM asset
             WHERE id IN
             <foreach item='i' collection='ids' open='(' separator=',' close=')'>#{i}</foreach>
            </script>
            """)
    List<Long> findIdsInTenant(@Param("ids") List<Long> ids);

    /**
     * M1-019 · 单条 AI 手动触发的轻量 exists(null 表示跨租户或不存在 → 404005)。
     */
    @TenantScoped(table = "asset", force = true)
    @Select("SELECT id FROM asset WHERE id = #{id}")
    Long findIdInTenant(@Param("id") Long id);

    /**
     * 软删单条:仅对尚未删除的素材生效(幂等)。TenantSqlRewriter 不改写 UPDATE,
     * 调用前必须先用 {@link #findIdInTenant(Long)} 做租户校验。
     */
    @Update("UPDATE asset SET is_deleted = TRUE, updated_at = NOW() WHERE id = #{id} AND is_deleted = FALSE")
    int softDeleteById(@Param("id") Long id);

    /**
     * 批量软删。调用前必须先用 {@link #findIdsInTenant(List)} 过滤越权 id。
     */
    @Update("""
            <script>
            UPDATE asset SET is_deleted = TRUE, updated_at = NOW()
             WHERE id IN
             <foreach item='i' collection='ids' open='(' separator=',' close=')'>#{i}</foreach>
               AND is_deleted = FALSE
            </script>
            """)
    int softDeleteBatch(@Param("ids") List<Long> ids);

    /**
     * 恢复单条:仅对处于回收站状态的素材生效(幂等)。
     */
    @Update("UPDATE asset SET is_deleted = FALSE, updated_at = NOW() WHERE id = #{id} AND is_deleted = TRUE")
    int restoreById(@Param("id") Long id);

    @Update("""
            <script>
            UPDATE asset SET is_deleted = FALSE, updated_at = NOW()
             WHERE id IN
             <foreach item='i' collection='ids' open='(' separator=',' close=')'>#{i}</foreach>
               AND is_deleted = TRUE
            </script>
            """)
    int restoreBatch(@Param("ids") List<Long> ids);

    /**
     * 元数据更新(title / notes 白名单)。null 字段跳过。
     * 调用前必须先用 {@link #findIdInTenant(Long)} 做租户校验。
     */
    int updateMeta(@Param("id") Long id,
                   @Param("title") String title,
                   @Param("notes") String notes);

    // ──────────────────────────────────────────────────────────────────────
    // 永久删除(回收站 · 清空全部)
    // 仅作用于 is_deleted = TRUE 的素材,物理 DELETE + 级联清理。
    // ──────────────────────────────────────────────────────────────────────

    /**
     * 从 ids 中筛出"当前租户且处于回收站(is_deleted=TRUE)"的子集,
     * 越权 id / 未删除 id / 不存在 id 会被过滤掉。
     */
    @TenantScoped(table = "asset", force = true)
    @Select("""
            <script>
            SELECT id FROM asset
             WHERE is_deleted = TRUE
               AND id IN
             <foreach item='i' collection='ids' open='(' separator=',' close=')'>#{i}</foreach>
            </script>
            """)
    List<Long> findTrashedIdsInTenant(@Param("ids") List<Long> ids);

    /**
     * 清空回收站(按 library 粒度):返回当前租户 · 指定素材库下全部已软删的 id。
     * library_id 为 null 时返回整个 workspace 的回收站。
     */
    @TenantScoped(table = "asset", force = true)
    @Select("""
            <script>
            SELECT id FROM asset
             WHERE is_deleted = TRUE
             <if test='libraryId != null'>
               AND library_id = #{libraryId}
             </if>
            </script>
            """)
    List<Long> findAllTrashedIds(@Param("libraryId") Long libraryId);

    /**
     * 查出一批素材的存储 key(原片 storage_url + 缩略图 thumbnail_url),
     * 供物理删除后异步清理对象存储对象。
     * 不带 TenantScoped:调用方已通过 {@link #findTrashedIdsInTenant(List)} 做过租户校验。
     */
    @Select("""
            <script>
            SELECT id, storage_url AS storageUrl, thumbnail_url AS thumbnailUrl
              FROM asset
             WHERE id IN
             <foreach item='i' collection='ids' open='(' separator=',' close=')'>#{i}</foreach>
            </script>
            """)
    List<com.reels.module.asset.entity.AssetStorageRef> findStorageRefsByIds(@Param("ids") List<Long> ids);

    /**
     * 从 ids 中筛出"被 finals 主表或 final_asset_usage 引用"的子集
     * (不区分 finals.is_deleted —— FK 约束不看软删,就算关联的成品已经软删,
     * 物理 DELETE asset 仍会因外键报错)。被引用的素材不能永久删除,需要用户
     * 先处理相关成品。
     */
    @Select("""
            <script>
            SELECT DISTINCT asset_id FROM (
                SELECT video_asset_id AS asset_id FROM finals
                 WHERE video_asset_id IN
                 <foreach item='i' collection='ids' open='(' separator=',' close=')'>#{i}</foreach>
                UNION
                SELECT cover_asset_id AS asset_id FROM finals
                 WHERE cover_asset_id IN
                 <foreach item='i' collection='ids' open='(' separator=',' close=')'>#{i}</foreach>
                UNION
                SELECT asset_id FROM final_asset_usage
                 WHERE asset_id IN
                 <foreach item='i' collection='ids' open='(' separator=',' close=')'>#{i}</foreach>
            ) t WHERE asset_id IS NOT NULL
            </script>
            """)
    List<Long> findIdsUsedByFinals(@Param("ids") List<Long> ids);

    /**
     * 手动清理 breakdown_hotspot_comment(FK 到 asset 无 ON DELETE CASCADE)。
     */
    @org.apache.ibatis.annotations.Delete("""
            <script>
            DELETE FROM breakdown_hotspot_comment
             WHERE asset_id IN
             <foreach item='i' collection='ids' open='(' separator=',' close=')'>#{i}</foreach>
            </script>
            """)
    int deleteHotspotCommentsByAssetIds(@Param("ids") List<Long> ids);

    /**
     * 手动清理 breakdown_hotspot(FK 到 asset 无 ON DELETE CASCADE)。
     * 注:breakdown_hotspot_comment.hotspot_id 有 CASCADE,上一步其实多余,但保留以防
     * 外键名字有 V26 以后的变体。
     */
    @org.apache.ibatis.annotations.Delete("""
            <script>
            DELETE FROM breakdown_hotspot
             WHERE asset_id IN
             <foreach item='i' collection='ids' open='(' separator=',' close=')'>#{i}</foreach>
            </script>
            """)
    int deleteHotspotsByAssetIds(@Param("ids") List<Long> ids);

    /**
     * 手动清理 breakdown_hotspot_task(FK 到 asset 无 ON DELETE CASCADE)。
     */
    @org.apache.ibatis.annotations.Delete("""
            <script>
            DELETE FROM breakdown_hotspot_task
             WHERE asset_id IN
             <foreach item='i' collection='ids' open='(' separator=',' close=')'>#{i}</foreach>
            </script>
            """)
    int deleteHotspotTasksByAssetIds(@Param("ids") List<Long> ids);

    /**
     * 物理 DELETE 一批素材。调用方必须:
     *   1) 先用 {@link #findTrashedIdsInTenant(List)} 做租户 + 回收站双重校验
     *   2) 先用 {@link #findIdsUsedByFinals(List)} 过滤掉被成品引用的 id
     *   3) 先调本 Mapper 的 deleteHotspot*ByAssetIds 系列清理 breakdown_* 子表
     * 其它子表(asset_folder_rels / asset_phashes / ai_parse_task / ai_analysis_result)
     * 已在 DDL 层配置 ON DELETE CASCADE,由 DB 自动清理。
     */
    @org.apache.ibatis.annotations.Delete("""
            <script>
            DELETE FROM asset
             WHERE is_deleted = TRUE
               AND id IN
             <foreach item='i' collection='ids' open='(' separator=',' close=')'>#{i}</foreach>
            </script>
            """)
    int permanentDeleteBatch(@Param("ids") List<Long> ids);

    /**
     * 原子递增下载次数。租户隔离走调用方先做 {@link #findIdInTenant(Long)} 校验,
     * 这里仅更新 is_deleted=FALSE 的素材。PostgreSQL 行锁保证并发安全。
     *
     * @return 受影响行数 · 1=成功,0=素材已删除(租户越权已在 Service 层拦截)
     */
    @Update("UPDATE asset SET download_count = download_count + 1 "
          + "WHERE id = #{id} AND is_deleted = FALSE")
    int incrementDownloadCount(@Param("id") Long id);
}
