package com.reels.module.ai.speech;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 语音识别整体结果包装。
 *
 * <p>plan §TASK-M1-023 原方法签名为 {@code List<SpeechSegment> recognize(Path)},
 * 但 Pipeline 同时需要完整 SRT 文本(写入 {@code asset.srt_content} 列,用于列表 / 详情直读),
 * 所以本项目实现把接口产出升级为 {@link SpeechResult} 包装(含 {@code srtText} + segments + cost/latency 审计)。
 * 已在 handoff 记录偏差。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SpeechResult {
    /** 原始 SRT 文本(UTF-8,无 BOM),供 asset.srt_content 列直接存。 */
    private String srtText;
    /** 解析后的分段,供 ai_analysis_result.whisper_segments JSONB 列存。 */
    private List<SpeechSegment> segments;
    /** 引擎耗时,毫秒。 */
    private long latencyMs;
    /** 成本审计 JSON 字符串,形如 {tokens, latency_ms, api_cost_cny, model}。 */
    private String costMeta;
}
