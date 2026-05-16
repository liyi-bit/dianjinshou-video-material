package com.reels.module.ai.speech;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 语音识别单段结果。M1-023 调整 5 · SpeechRecognitionEngine 接口统一产出。
 *
 * <p>与 {@code SrtGenerator.Segment} 的差异:SrtGenerator.Segment 用毫秒 long,
 * 本类按 plan 规范用 double 秒(便于 M3 切换引擎时对齐云端 API 的秒级语义)。</p>
 *
 * <p>confidence 字段:whisper-local 实现暂写 1.0(whisper.cpp 不返回置信度),
 * M3 {@code TencentCloudASREngine} / 其它云 ASR 会返回真实值。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SpeechSegment {
    /** 起始秒(精度 3 位小数)。 */
    private double startTime;
    /** 结束秒(精度 3 位小数)。 */
    private double endTime;
    /** 识别文本。 */
    private String text;
    /** 置信度 [0,1],不支持的引擎写 1.0。 */
    private double confidence;
}
