package com.reels.module.breakdown.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.common.typehandler.StringArrayTypeHandler;
import com.reels.module.breakdown.entity.BreakdownHotspot;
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
public interface BreakdownHotspotMapper {

    @Insert("""
            INSERT INTO breakdown_hotspot
                (hotspot_id, asset_id, org_id, workspace_id,
                 start_ms, end_ms, title, category,
                 product_display, key_elements, content_strategy, production_skill, hotspot_relation,
                 tags, score, source, task_id, created_by)
            VALUES
                (#{hotspotId}, #{assetId}, #{orgId}, #{workspaceId},
                 #{startMs}, #{endMs}, #{title}, #{category},
                 #{productDisplay}, #{keyElements}, #{contentStrategy}, #{productionSkill}, #{hotspotRelation},
                 COALESCE(#{tags,jdbcType=ARRAY,typeHandler=com.reels.common.typehandler.StringArrayTypeHandler}, ARRAY[]::TEXT[]),
                 #{score}, COALESCE(#{source}, 'ai'), #{taskId}, #{createdBy})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(BreakdownHotspot row);

    @TenantScoped(table = "breakdown_hotspot")
    @Select("""
            SELECT id, hotspot_id, asset_id, org_id, workspace_id,
                   start_ms, end_ms, title, category,
                   product_display, key_elements, content_strategy, production_skill, hotspot_relation,
                   tags, score, source, task_id, created_by, created_at
              FROM breakdown_hotspot
             WHERE asset_id = #{assetId}
             ORDER BY start_ms ASC
            """)
    @Results({
            @Result(column = "hotspot_id", property = "hotspotId"),
            @Result(column = "asset_id", property = "assetId"),
            @Result(column = "org_id", property = "orgId"),
            @Result(column = "workspace_id", property = "workspaceId"),
            @Result(column = "start_ms", property = "startMs"),
            @Result(column = "end_ms", property = "endMs"),
            @Result(column = "product_display", property = "productDisplay"),
            @Result(column = "key_elements", property = "keyElements"),
            @Result(column = "content_strategy", property = "contentStrategy"),
            @Result(column = "production_skill", property = "productionSkill"),
            @Result(column = "hotspot_relation", property = "hotspotRelation"),
            @Result(column = "tags", property = "tags", typeHandler = StringArrayTypeHandler.class),
            @Result(column = "task_id", property = "taskId"),
            @Result(column = "created_by", property = "createdBy"),
            @Result(column = "created_at", property = "createdAt"),
    })
    List<BreakdownHotspot> listByAssetId(@Param("assetId") Long assetId);

    @TenantScoped(table = "breakdown_hotspot")
    @Select("""
            SELECT id, hotspot_id, asset_id, org_id, workspace_id,
                   start_ms, end_ms, title, category,
                   product_display, key_elements, content_strategy, production_skill, hotspot_relation,
                   tags, score, source, task_id, created_by, created_at
              FROM breakdown_hotspot
             WHERE hotspot_id = #{hotspotId}
             LIMIT 1
            """)
    @Results({
            @Result(column = "hotspot_id", property = "hotspotId"),
            @Result(column = "asset_id", property = "assetId"),
            @Result(column = "org_id", property = "orgId"),
            @Result(column = "workspace_id", property = "workspaceId"),
            @Result(column = "start_ms", property = "startMs"),
            @Result(column = "end_ms", property = "endMs"),
            @Result(column = "product_display", property = "productDisplay"),
            @Result(column = "key_elements", property = "keyElements"),
            @Result(column = "content_strategy", property = "contentStrategy"),
            @Result(column = "production_skill", property = "productionSkill"),
            @Result(column = "hotspot_relation", property = "hotspotRelation"),
            @Result(column = "tags", property = "tags", typeHandler = StringArrayTypeHandler.class),
            @Result(column = "task_id", property = "taskId"),
            @Result(column = "created_by", property = "createdBy"),
            @Result(column = "created_at", property = "createdAt"),
    })
    BreakdownHotspot findByHotspotId(@Param("hotspotId") String hotspotId);

    /**
     * 更新爆点内容 —— 所有字段都是可选的(PATCH 语义);传 null 的字段保持不变。
     * COALESCE 针对标量即可;tags 需要用 COALESCE + typeHandler 特殊处理。
     */
    @TenantScoped(table = "breakdown_hotspot")
    @Update("""
            UPDATE breakdown_hotspot
               SET start_ms         = COALESCE(#{startMs}, start_ms),
                   end_ms           = COALESCE(#{endMs}, end_ms),
                   title            = COALESCE(#{title}, title),
                   category         = COALESCE(#{category}, category),
                   product_display  = COALESCE(#{productDisplay}, product_display),
                   key_elements     = COALESCE(#{keyElements}, key_elements),
                   content_strategy = COALESCE(#{contentStrategy}, content_strategy),
                   production_skill = COALESCE(#{productionSkill}, production_skill),
                   hotspot_relation = COALESCE(#{hotspotRelation}, hotspot_relation),
                   tags             = COALESCE(#{tags,jdbcType=ARRAY,typeHandler=com.reels.common.typehandler.StringArrayTypeHandler}, tags),
                   score            = COALESCE(#{score}, score)
             WHERE hotspot_id = #{hotspotId}
            """)
    int updateById(@Param("hotspotId") String hotspotId,
                   @Param("startMs") Integer startMs,
                   @Param("endMs") Integer endMs,
                   @Param("title") String title,
                   @Param("category") String category,
                   @Param("productDisplay") String productDisplay,
                   @Param("keyElements") String keyElements,
                   @Param("contentStrategy") String contentStrategy,
                   @Param("productionSkill") String productionSkill,
                   @Param("hotspotRelation") String hotspotRelation,
                   @Param("tags") String[] tags,
                   @Param("score") Integer score);

    @TenantScoped(table = "breakdown_hotspot")
    @Delete("""
            DELETE FROM breakdown_hotspot
             WHERE hotspot_id = #{hotspotId}
            """)
    int deleteByHotspotId(@Param("hotspotId") String hotspotId);

    /** 爆点分析完成时清除旧结果再写入新结果(幂等重跑)。NULL 区间=全片。 */
    @Delete("""
            DELETE FROM breakdown_hotspot
             WHERE asset_id = #{assetId}
               AND source = 'ai'
               AND (CAST(#{startMs,jdbcType=INTEGER} AS INTEGER) IS NULL
                    OR start_ms >= CAST(#{startMs,jdbcType=INTEGER} AS INTEGER))
               AND (CAST(#{endMs,jdbcType=INTEGER} AS INTEGER) IS NULL
                    OR end_ms   <= CAST(#{endMs,jdbcType=INTEGER} AS INTEGER))
            """)
    int deleteAiByAssetId(@Param("assetId") Long assetId,
                          @Param("startMs") Integer startMs,
                          @Param("endMs") Integer endMs);
}
