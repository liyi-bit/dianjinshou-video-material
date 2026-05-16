package com.reels.module.ai.speech;

import com.reels.common.ErrorCode;
import com.reels.config.AiInfraProperties;
import com.reels.infrastructure.ffmpeg.FFmpegService;
import com.reels.module.ai.speech.tencent.TencentCloudAsrClient;
import com.reels.module.settings.entity.WorkspaceSettingsJson;
import com.reels.module.settings.service.AiModelSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 腾讯云 ASR 引擎 · M3 切换目标(本地 Whisper 的替代)。
 *
 * <p>流程:<ol>
 *   <li>{@link FFmpegService#extractAudio} 抽 16k 单声道 mp3(极低码率,典型 1-5 分钟短视频 < 1MB)</li>
 *   <li>{@link TencentCloudAsrClient#recognizeFile} 走腾讯云「录音文件识别」异步接口,
 *       base64 内联上传 + 轮询 {@code DescribeTaskStatus} 直到完成</li>
 *   <li>拼装标准 SRT 文本 + {@link SpeechSegment} 列表,供
 *       {@link com.reels.module.ai.AiAnalysisPipeline#runP1} 写入 {@code asset.srt_content}</li>
 * </ol>
 *
 * <p>凭证从当前 workspace 的 {@code settings::jsonb} 的 {@code aiModel.speech} 子节点读出,
 * 未配置 → {@code TENCENT_ASR_KEY_MISSING}。</p>
 *
 * <p>装配条件:{@code reels.ai.speech.engine=tencent-cloud-asr}(M3 默认)。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
        name = "reels.ai.speech.engine",
        havingValue = "tencent-cloud-asr")
public class TencentCloudAsrEngine implements SpeechRecognitionEngine {

    /** 单段超过此字符数就触发二次切分 */
    private static final int MAX_SEGMENT_CHARS = 40;
    /** 句号类标点(句末) */
    private static final String SENTENCE_END_PATTERN = "(?<=[。！？…]+)";
    /** 逗号类标点(句中) */
    private static final String CLAUSE_PATTERN = "(?<=[，,、；;：:]+)";
    /** 句末标点字符集(用于词级拆分) */
    private static final String SENTENCE_END_PUNCT = "。！？…";
    /** 句中标点字符集(用于词级拆分) */
    private static final String CLAUSE_PUNCT = "，,、；;：:";

    private final FFmpegService ffmpegService;
    private final TencentCloudAsrClient asrClient;
    private final AiInfraProperties aiInfraProperties;
    private final AiModelSettingsService settingsService;

    @Override
    public SpeechResult recognize(Path mediaPath) {
        long t0 = System.currentTimeMillis();

        // 1. 准备音频产出路径
        Path workDir = Path.of(aiInfraProperties.getFfmpeg().getWorkDir(), "tencent-asr").toAbsolutePath();
        String stem = mediaPath.getFileName().toString();
        int dot = stem.lastIndexOf('.');
        if (dot >= 0) stem = stem.substring(0, dot);
        Path outMp3 = workDir.resolve(stem + ".mp3");

        // 2. 抽音轨
        ffmpegService.extractAudio(mediaPath, outMp3);

        byte[] audioBytes;
        try {
            audioBytes = Files.readAllBytes(outMp3);
        } catch (Exception e) {
            log.error("[tencent-asr] read audio failed: {}", outMp3, e);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
        if (audioBytes.length == 0) {
            log.error("[tencent-asr] extracted audio is empty: {}", outMp3);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
        if (audioBytes.length > TencentCloudAsrClient.MAX_AUDIO_BYTES) {
            log.warn("[tencent-asr] audio too large: {} bytes > {} limit",
                    audioBytes.length, TencentCloudAsrClient.MAX_AUDIO_BYTES);
            throw ErrorCode.TENCENT_ASR_AUDIO_TOO_LARGE.toException();
        }

        // 3. 读工作区凭证(未脱敏)
        WorkspaceSettingsJson.AiModel.Speech speech = settingsService.resolveSpeechCredentialsRaw();
        if (speech == null) {
            log.warn("[tencent-asr] no credentials configured for current workspace");
            throw ErrorCode.TENCENT_ASR_KEY_MISSING.toException();
        }

        // 4. 调接口
        TencentCloudAsrClient.RecognizeResult r = asrClient.recognizeFile(
                speech.getSecretId(), speech.getSecretKey(), audioBytes, "mp3");

        // 5. 拼 SRT + segments
        // 先把 ASR 返回的原始分句转成 SpeechSegment；
        // 若只有 1 条（口播语速流畅、无停顿，ASR 未自动断句），则按标点做二次切分。
        List<TencentCloudAsrClient.Sentence> rawSentences = new ArrayList<>(r.sentences());

        // 兜底:没有任何分句时用 fullText 构造一条占位
        if (rawSentences.isEmpty() && r.fullText() != null && !r.fullText().isBlank()) {
            rawSentences.add(new TencentCloudAsrClient.Sentence(0L, 0L, r.fullText().trim(), 1.0));
        }

        // 口播后处理:对所有超长段按标点二次切分,利用词级时间戳精确定位
        List<TencentCloudAsrClient.Sentence> refined = new ArrayList<>();
        int beforeSize = rawSentences.size();
        for (TencentCloudAsrClient.Sentence s : rawSentences) {
            String txt = s.text() == null ? "" : s.text().trim();
            if (txt.length() <= MAX_SEGMENT_CHARS) {
                refined.add(s);
            } else if (!s.words().isEmpty()) {
                // 有词级时间戳 → 精确拆分
                List<TencentCloudAsrClient.Sentence> split =
                        splitWithWordTimestamps(s, SENTENCE_END_PUNCT);
                for (TencentCloudAsrClient.Sentence p : split) {
                    if (p.text().length() <= MAX_SEGMENT_CHARS) {
                        refined.add(p);
                    } else {
                        refined.addAll(splitWithWordTimestamps(p, CLAUSE_PUNCT));
                    }
                }
            } else {
                // 无词级数据 → 退化到字符比例估算
                List<TencentCloudAsrClient.Sentence> pass1 =
                        splitByPunctuation(txt, s.startMs(), s.endMs(), SENTENCE_END_PATTERN);
                for (TencentCloudAsrClient.Sentence p : pass1) {
                    String pt = p.text() == null ? "" : p.text().trim();
                    if (pt.length() <= MAX_SEGMENT_CHARS) {
                        refined.add(p);
                    } else {
                        refined.addAll(splitByPunctuation(pt, p.startMs(), p.endMs(), CLAUSE_PATTERN));
                    }
                }
            }
        }
        if (refined.size() > beforeSize) {
            log.info("[tencent-asr] segment refinement: {} → {} segments", beforeSize, refined.size());
        }
        rawSentences = refined;

        List<SpeechSegment> segments = new ArrayList<>(rawSentences.size());
        StringBuilder srt = new StringBuilder();
        int idx = 1;
        for (TencentCloudAsrClient.Sentence s : rawSentences) {
            String text = s.text() == null ? "" : s.text().trim();
            if (text.isEmpty()) continue;
            long startMs = Math.max(0, s.startMs());
            long endMs = Math.max(startMs, s.endMs());
            srt.append(idx).append('\n')
                    .append(formatSrtTime(startMs)).append(" --> ").append(formatSrtTime(endMs)).append('\n')
                    .append(text).append("\n\n");
            segments.add(new SpeechSegment(
                    startMs / 1000.0,
                    endMs / 1000.0,
                    text,
                    s.confidence()));
            idx++;
        }

        long latency = System.currentTimeMillis() - t0;
        // 成本审计:录音文件识别官方定价约 0.012 元/秒(音频时长)。此处用最后一句 endMs 近似总时长。
        double audioSec = segments.isEmpty() ? 0
                : segments.get(segments.size() - 1).getEndTime();
        double costCny = audioSec * 0.012;
        String costMeta = String.format(
                "{\"tokens\":0,\"latency_ms\":%d,\"api_cost_cny\":%.4f,\"model\":\"16k_zh_video\",\"stage\":\"P1\"}",
                latency, costCny);

        log.info("[tencent-asr] recognize done media={} segments={} latency={}ms",
                mediaPath.getFileName(), segments.size(), latency);
        return new SpeechResult(srt.toString(), segments, latency, costMeta);
    }

    @Override
    public String engineName() {
        return "tencent-cloud-asr";
    }

    /**
     * 利用词级时间戳在标点处精确切分。遍历词列表,遇到以指定标点结尾的词就断句,
     * 每段的起止时间直接取首词 offsetStartMs 和尾词 offsetEndMs。
     */
    private static List<TencentCloudAsrClient.Sentence> splitWithWordTimestamps(
            TencentCloudAsrClient.Sentence sentence, String punctChars) {
        List<TencentCloudAsrClient.Word> words = sentence.words();
        if (words == null || words.isEmpty()) {
            return List.of(sentence);
        }

        List<TencentCloudAsrClient.Sentence> result = new ArrayList<>();
        StringBuilder buf = new StringBuilder();
        List<TencentCloudAsrClient.Word> segWords = new ArrayList<>();

        for (TencentCloudAsrClient.Word w : words) {
            buf.append(w.word());
            segWords.add(w);

            // 判断当前词是否以目标标点结尾
            String trimmed = w.word().trim();
            if (!trimmed.isEmpty() && punctChars.indexOf(trimmed.charAt(trimmed.length() - 1)) >= 0) {
                String segText = buf.toString().trim();
                if (!segText.isEmpty()) {
                    long segStart = segWords.get(0).offsetStartMs();
                    long segEnd = segWords.get(segWords.size() - 1).offsetEndMs();
                    result.add(new TencentCloudAsrClient.Sentence(
                            segStart, segEnd, segText, 1.0, List.copyOf(segWords)));
                }
                buf.setLength(0);
                segWords.clear();
            }
        }

        // 尾巴(最后一段没有以标点结尾)
        if (!segWords.isEmpty()) {
            String segText = buf.toString().trim();
            if (!segText.isEmpty()) {
                long segStart = segWords.get(0).offsetStartMs();
                long segEnd = segWords.get(segWords.size() - 1).offsetEndMs();
                result.add(new TencentCloudAsrClient.Sentence(
                        segStart, segEnd, segText, 1.0, List.copyOf(segWords)));
            }
        }

        return result.isEmpty() ? List.of(sentence) : result;
    }

    /**
     * 按指定标点正则把一段文字切分成多句，并按字符数比例分配时间戳。
     *
     * <p>口播视频语速均匀，字符数比例在 ±1s 误差内对均速口播足够准确。</p>
     *
     * @param splitPattern lookbehind 正则，如 {@code (?<=[。！？…]+)} 或 {@code (?<=[，,、；;：:]+)}
     */
    private static List<TencentCloudAsrClient.Sentence> splitByPunctuation(
            String text, long startMs, long endMs, String splitPattern) {
        if (text == null || text.isBlank()) return List.of();
        long durationMs = Math.max(0, endMs - startMs);

        String[] parts = text.split(splitPattern);
        List<TencentCloudAsrClient.Sentence> result = new ArrayList<>(parts.length);

        int totalChars = text.length();
        int charsSoFar = 0;
        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                charsSoFar += part.length();
                continue;
            }
            long segStart = startMs + (totalChars == 0 ? 0 : durationMs * charsSoFar / totalChars);
            charsSoFar += part.length();
            long segEnd = startMs + (totalChars == 0 ? durationMs : durationMs * charsSoFar / totalChars);
            result.add(new TencentCloudAsrClient.Sentence(segStart, segEnd, trimmed, 1.0));
        }
        return result.isEmpty() ? List.of(new TencentCloudAsrClient.Sentence(startMs, endMs, text, 1.0)) : result;
    }

    /** 腾讯云 ASR 返回 ms,转换为 SRT 标准格式 HH:MM:SS,mmm。 */
    private static String formatSrtTime(long totalMs) {
        if (totalMs < 0) totalMs = 0;
        long hours = totalMs / 3_600_000L;
        long minutes = (totalMs % 3_600_000L) / 60_000L;
        long seconds = (totalMs % 60_000L) / 1000L;
        long millis = totalMs % 1000L;
        return String.format("%02d:%02d:%02d,%03d", hours, minutes, seconds, millis);
    }
}
