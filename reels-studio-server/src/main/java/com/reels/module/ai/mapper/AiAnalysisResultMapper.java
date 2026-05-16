package com.reels.module.ai.mapper;

import com.reels.module.ai.entity.AiAnalysisResult;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * V6 · ai_analysis_result 写入路径。
 *
 * <p>写路径走 XML(多 JSONB cast),读路径走 annotation(简单场景)。
 * SELECT 会被 TenantSqlRewriter 追加 org_id/workspace_id 条件,满足 F5 跨租户 404。</p>
 */
@Mapper
public interface AiAnalysisResultMapper {

    /** 插入一行分析结果。JSONB 字段走 ::jsonb cast(见 XML)。 */
    int insert(AiAnalysisResult row);

    /**
     * 查询某素材最近一次指定级别的分析结果。
     * 会被 TenantSqlRewriter 追加 org_id/workspace_id 条件。
     */
    @Select("""
            SELECT id, asset_id, org_id, workspace_id, level,
                   CAST(ffprobe_meta AS TEXT) AS ffprobe_meta,
                   thumbnail_url, keyframe_urls, phash,
                   whisper_srt,
                   CAST(whisper_segments AS TEXT) AS whisper_segments,
                   vision_tags, vision_summary,
                   CAST(vision_raw AS TEXT) AS vision_raw,
                   CAST(cost_meta AS TEXT) AS cost_meta,
                   created_at
              FROM ai_analysis_result
             WHERE asset_id = #{assetId}
               AND level = #{level}
             ORDER BY created_at DESC
             LIMIT 1
            """)
    AiAnalysisResult findLatestByAssetAndLevel(@Param("assetId") Long assetId,
                                               @Param("level") String level);
}
