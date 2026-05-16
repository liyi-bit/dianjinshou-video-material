package com.reels.module.ai.speech;

import java.nio.file.Path;

/**
 * 语音识别引擎抽象 · M1-023(调整 5 铺路)。
 *
 * <p>M1 默认实现 {@link WhisperLocalEngine}(本地 FFmpeg 8.1 内置 whisper 滤镜,
 * 零成本 / 无网络依赖)。M3 追加 {@code TencentCloudASREngine}(腾讯云 ASR,
 * 中文 / 方言更准但收费),通过 {@code reels.ai.speech.engine} 配置切换。</p>
 *
 * <p><b>plan 偏差记录</b>:plan §TASK-M1-023 方法签名写 {@code List<SpeechSegment> recognize(Path)},
 * 本项目把返回升级为 {@link SpeechResult} 包装,同时携带原始 SRT 文本
 * (Pipeline 要写 {@code asset.srt_content} 列)+ 延迟 / 成本元数据。
 * 对比 plan 原签名,新签名是超集,不丢失任何信息。</p>
 */
public interface SpeechRecognitionEngine {

    /**
     * 对音频或包含音轨的视频做语音转写。
     *
     * @param mediaPath 本地媒体文件路径(mp4/mp3/wav 等,whisper-local 走 ffmpeg 滤镜直接吃视频)
     * @return 识别结果(srtText + segments + 成本元数据)
     */
    SpeechResult recognize(Path mediaPath);

    /**
     * 引擎名称(小写下划线),用于审计日志 / cost_meta.model 字段 / 前端展示。
     * 对应 {@code reels.ai.speech.engine} 配置值。
     */
    String engineName();
}
