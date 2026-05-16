package com.reels.module.script.service;

import com.reels.module.ai.entity.AiAnalysisResult;
import com.reels.module.ai.mapper.AiAnalysisResultMapper;
import com.reels.module.breakdown.entity.BreakdownHotspot;
import com.reels.module.breakdown.mapper.BreakdownHotspotMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * M3 · 把单条素材的 AI 可用数据从 3 张表聚合成一个上下文值对象,
 * 供 {@link ScriptGeneratePrompt} 按分层优先级塞进 prompt。
 *
 * <p>数据源优先级(决定 prompt 顺序):<ol>
 *   <li>P1 口播稿:{@code ai_analysis_result.whisper_srt / whisper_segments}</li>
 *   <li>拉片爆点:{@code breakdown_hotspot}</li>
 *   <li>P2 视觉解析:{@code ai_analysis_result.vision_summary / vision_tags / vision_raw}</li>
 * </ol>
 *
 * <p>三者任一非空即 {@link #hasAny() hasAny} 为 true,Service 允许生成脚本;
 * 全空则 Service 抛 {@code SCRIPT_AI_GEN_NO_CONTEXT(422001)}。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScriptContextPacker {

    private final AiAnalysisResultMapper resultMapper;
    private final BreakdownHotspotMapper hotspotMapper;

    public ScriptContext pack(Long assetId) {
        AiAnalysisResult p1 = resultMapper.findLatestByAssetAndLevel(assetId, "P1");
        AiAnalysisResult p2 = resultMapper.findLatestByAssetAndLevel(assetId, "P2");
        List<BreakdownHotspot> hotspots = hotspotMapper.listByAssetId(assetId);

        ScriptContext ctx = new ScriptContext();
        ctx.assetId = assetId;

        if (p1 != null) {
            ctx.srt = p1.getWhisperSrt();
            ctx.segmentsJson = p1.getWhisperSegments();
        }
        if (p2 != null) {
            ctx.visionSummary = p2.getVisionSummary();
            ctx.visionTags = p2.getVisionTags();
            ctx.visionRaw = p2.getVisionRaw();
        }
        ctx.hotspots = hotspots == null ? Collections.emptyList() : hotspots;

        log.info("[script.ctx] asset={} hasSrt={} hasVision={} hotspots={}",
                assetId,
                ctx.hasSrt(),
                ctx.hasVision(),
                ctx.hotspots.size());
        return ctx;
    }

    /**
     * 轻量预检:三张表各查一次 exists,返回三个 boolean 给前端 Dialog 显示 chips。
     * 不拉全量数据,避免 srt/vision_raw 大字段网络传输。
     */
    public Preflight preflight(Long assetId) {
        AiAnalysisResult p1 = resultMapper.findLatestByAssetAndLevel(assetId, "P1");
        AiAnalysisResult p2 = resultMapper.findLatestByAssetAndLevel(assetId, "P2");
        List<BreakdownHotspot> hotspots = hotspotMapper.listByAssetId(assetId);

        Preflight pf = new Preflight();
        pf.hasSrt = p1 != null && p1.getWhisperSrt() != null && !p1.getWhisperSrt().isBlank();
        pf.hasVision = p2 != null && (
                (p2.getVisionSummary() != null && !p2.getVisionSummary().isBlank())
                || (p2.getVisionTags() != null && p2.getVisionTags().length > 0)
                || (p2.getVisionRaw() != null && !p2.getVisionRaw().isBlank())
        );
        pf.hasHotspots = hotspots != null && !hotspots.isEmpty();
        return pf;
    }

    /** 上下文值对象。字段故意用 public,避免大量 getter 样板。 */
    public static class ScriptContext {
        public Long assetId;

        // P1 · 口播稿
        public String srt;
        public String segmentsJson;

        // P2 · 视觉解析
        public String visionSummary;
        public String[] visionTags;
        public String visionRaw;

        // 拉片爆点
        public List<BreakdownHotspot> hotspots = Collections.emptyList();

        public boolean hasSrt() {
            return srt != null && !srt.isBlank();
        }
        public boolean hasVision() {
            return (visionSummary != null && !visionSummary.isBlank())
                    || (visionTags != null && visionTags.length > 0)
                    || (visionRaw != null && !visionRaw.isBlank());
        }
        public boolean hasHotspots() {
            return hotspots != null && !hotspots.isEmpty();
        }
        public boolean hasAny() {
            return hasSrt() || hasVision() || hasHotspots();
        }
    }

    /** 预检结果,直接序列化给前端。 */
    public static class Preflight {
        public boolean hasSrt;
        public boolean hasVision;
        public boolean hasHotspots;
    }
}
