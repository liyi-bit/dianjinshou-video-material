package com.reels.module.ai.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * V6 · ai_analysis_result 行实体。
 *
 * <p>每次 P0/P1/P2 管线跑完都写入一行(同 assetId 可多行,按 level + created_at 区分),
 * 便于审计和重跑。</p>
 *
 * <p>JSONB 列(ffprobe_meta / whisper_segments / vision_raw / cost_meta)在 entity 层
 * 用 JSON 字符串承载,Mapper SQL 用 {@code ::jsonb} 显式 cast,
 * 避免引入额外 typehandler。</p>
 */
@Data
public class AiAnalysisResult {
    private Long id;
    private Long assetId;
    private Long orgId;
    private Long workspaceId;

    /** P0 / P1 / P2 */
    private String level;

    // P0 产物
    private String ffprobeMeta;     // JSON string → ::jsonb
    private String thumbnailUrl;
    private String[] keyframeUrls;  // PG TEXT[] · StringArrayTypeHandler
    private String phash;

    // P1 产物
    private String whisperSrt;
    private String whisperSegments; // JSON string → ::jsonb

    // P2 产物
    private String[] visionTags;
    private String visionSummary;
    private String visionRaw;       // JSON string → ::jsonb

    // 成本审计
    private String costMeta;        // JSON string → ::jsonb

    private OffsetDateTime createdAt;
}
