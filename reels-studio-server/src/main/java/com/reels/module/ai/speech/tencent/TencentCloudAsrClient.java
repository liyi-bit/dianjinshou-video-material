package com.reels.module.ai.speech.tencent;

import com.reels.common.ErrorCode;
import com.tencentcloudapi.asr.v20190614.AsrClient;
import com.tencentcloudapi.asr.v20190614.models.CreateRecTaskRequest;
import com.tencentcloudapi.asr.v20190614.models.CreateRecTaskResponse;
import com.tencentcloudapi.asr.v20190614.models.DescribeTaskStatusRequest;
import com.tencentcloudapi.asr.v20190614.models.DescribeTaskStatusResponse;
import com.tencentcloudapi.asr.v20190614.models.SentenceDetail;
import com.tencentcloudapi.asr.v20190614.models.TaskStatus;
import com.tencentcloudapi.common.Credential;
import com.tencentcloudapi.common.exception.TencentCloudSDKException;
import com.tencentcloudapi.common.profile.ClientProfile;
import com.tencentcloudapi.common.profile.HttpProfile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * 腾讯云 ASR 客户端封装(TASK-SETTINGS-AI-MODEL)。
 *
 * <p>当前只提供"鉴权测试"一个能力:用一对 SecretId/SecretKey 构造 AsrClient,
 * 发一个 `DescribeTaskStatus` 请求(传不存在的 TaskId),观察响应:</p>
 * <ul>
 *   <li>SDK 异常包含 `AuthFailure` / `SignatureFailure` 等鉴权码 → 凭证无效</li>
 *   <li>SDK 异常是业务错误(如 InvalidParameter / ResourceNotFound) → 鉴权通过,只是 TaskId 不存在,这是我们期望的</li>
 *   <li>成功响应 → 鉴权通过(概率极低,taskId=1 可能正好存在)</li>
 *   <li>网络 / 超时 → 返回 network 错误文案</li>
 * </ul>
 *
 * <p>M3 实装"真实语音识别 pipeline"时,会在同个包下追加 `TencentCloudAsrEngine`
 * 实现 {@link com.reels.module.ai.speech.SpeechRecognitionEngine},本客户端复用。</p>
 */
@Slf4j
@Component
public class TencentCloudAsrClient {

    private static final String REGION = "ap-guangzhou";
    private static final String ENDPOINT = "asr.tencentcloudapi.com";
    private static final int CONNECT_TIMEOUT_SEC = 5;
    private static final int READ_TIMEOUT_SEC = 5;

    /**
     * 鉴权测试。
     *
     * @return ok=true 表示凭证有效(不管 taskId 是否存在),ok=false 表示凭证无效或网络错。
     */
    public TestResult testCredentials(String secretId, String secretKey) {
        if (secretId == null || secretId.isBlank() || secretKey == null || secretKey.isBlank()) {
            return new TestResult(false, "SecretId / SecretKey 不能为空");
        }
        try {
            Credential cred = new Credential(secretId, secretKey);
            HttpProfile httpProfile = new HttpProfile();
            httpProfile.setEndpoint(ENDPOINT);
            httpProfile.setConnTimeout(CONNECT_TIMEOUT_SEC);
            httpProfile.setReadTimeout(READ_TIMEOUT_SEC);
            ClientProfile clientProfile = new ClientProfile();
            clientProfile.setHttpProfile(httpProfile);

            AsrClient client = new AsrClient(cred, REGION, clientProfile);

            DescribeTaskStatusRequest req = new DescribeTaskStatusRequest();
            // 用一个几乎不会存在的 taskId,目的只是触发一次鉴权+参数校验往返
            req.setTaskId(1L);
            client.DescribeTaskStatus(req);
            // 极小概率命中,视为鉴权通过
            return new TestResult(true, "连接成功");
        } catch (TencentCloudSDKException e) {
            String errCode = e.getErrorCode() == null ? "" : e.getErrorCode();
            // 鉴权类错误码:AuthFailure.SignatureFailure / SecretIdNotFound / TokenFailure 等都以 AuthFailure 开头
            if (errCode.startsWith("AuthFailure")) {
                log.info("[tencent-asr] credential test failed: code={} msg={}", errCode, e.getMessage());
                return new TestResult(false, "SecretId / SecretKey 无效: " + errCode);
            }
            // UnauthorizedOperation 也算鉴权问题
            if ("UnauthorizedOperation".equals(errCode)) {
                return new TestResult(false, "该账号无访问权限: " + errCode);
            }
            // 其他业务错误码(InvalidParameter / ResourceNotFound / InternalError)都意味着鉴权已通过
            log.info("[tencent-asr] credential test passed with business error: code={}", errCode);
            return new TestResult(true, "连接成功 (鉴权通过)");
        } catch (Exception e) {
            log.warn("[tencent-asr] credential test network error: {}", e.getMessage());
            return new TestResult(false, "网络错误: " + e.getMessage());
        }
    }

    /** 内部测试结果载体,避免 controller 直接依赖 SpeechTestResult。 */
    public record TestResult(boolean ok, String message) {}

    // ═════════════════════════════════════════════════════════════
    // 真实转写 · M3 录音文件识别(异步)
    // ═════════════════════════════════════════════════════════════

    /** 单次转写最长等待时间。腾讯云 ASR 录音文件识别对 1-5 分钟音频通常 30-90s 完成。 */
    private static final long RECOGNIZE_TIMEOUT_MS = 10 * 60 * 1000L;
    /** 轮询间隔。 */
    private static final long POLL_INTERVAL_MS = 5_000L;
    /** 录音文件识别 Data 字段的 base64 上限,官方 5MB。 */
    public static final int MAX_AUDIO_BYTES = 5 * 1024 * 1024;

    /**
     * M3 · 录音文件识别(异步)—— 提交音频 → 轮询任务 → 返回分句结果。
     *
     * <p>采用 `SourceType=1` base64 内联上传,避开 COS 依赖。
     * 引擎模型固定 `16k_zh_video`(视频优化的 16kHz 中文普通话)。</p>
     *
     * @param secretId    腾讯云 SecretId
     * @param secretKey   腾讯云 SecretKey
     * @param audioBytes  音频字节(建议为 16k 单声道 mp3,调用方负责压缩)
     * @param voiceFormat 音频格式,如 "mp3" / "wav" / "m4a"
     * @return 转写结果(分句 + 延迟 + 原始 JSON)
     */
    public RecognizeResult recognizeFile(String secretId, String secretKey,
                                         byte[] audioBytes, String voiceFormat) {
        if (secretId == null || secretId.isBlank() || secretKey == null || secretKey.isBlank()) {
            throw ErrorCode.TENCENT_ASR_KEY_MISSING.toException();
        }
        if (audioBytes == null || audioBytes.length == 0) {
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
        if (audioBytes.length > MAX_AUDIO_BYTES) {
            throw ErrorCode.TENCENT_ASR_AUDIO_TOO_LARGE.toException();
        }

        long t0 = System.currentTimeMillis();

        Credential cred = new Credential(secretId, secretKey);
        HttpProfile httpProfile = new HttpProfile();
        httpProfile.setEndpoint(ENDPOINT);
        httpProfile.setConnTimeout(10);
        // 录音文件识别轮询期间,每次 DescribeTaskStatus 本身应快速返回;
        // 这里放宽到 30s,避免网络抖动导致整个流程提前失败。
        httpProfile.setReadTimeout(30);
        ClientProfile clientProfile = new ClientProfile();
        clientProfile.setHttpProfile(httpProfile);

        AsrClient client = new AsrClient(cred, REGION, clientProfile);

        // 1. 提交录音文件识别任务
        long taskId;
        try {
            CreateRecTaskRequest req = new CreateRecTaskRequest();
            req.setEngineModelType("16k_zh_video");
            req.setChannelNum(1L);
            // ResTextFormat=2 带详细分句时间戳(StartMs / EndMs / FinalSentence)
            req.setResTextFormat(2L);
            req.setSourceType(1L);
            req.setData(Base64.getEncoder().encodeToString(audioBytes));
            req.setDataLen((long) audioBytes.length);
            // 腾讯云 ASR v20190614 的 CreateRecTaskRequest 没有显式 VoiceFormat 字段,
            // 由 EngineModelType + 音频字节自动识别。voiceFormat 参数保留给未来新版 SDK 用。

            CreateRecTaskResponse resp = client.CreateRecTask(req);
            if (resp == null || resp.getData() == null || resp.getData().getTaskId() == null) {
                log.error("[tencent-asr] CreateRecTask returned empty taskId");
                throw ErrorCode.TENCENT_ASR_TASK_FAILED.toException();
            }
            taskId = resp.getData().getTaskId();
            log.info("[tencent-asr] submit ok audioBytes={} taskId={}", audioBytes.length, taskId);
        } catch (TencentCloudSDKException e) {
            log.error("[tencent-asr] CreateRecTask failed: code={} msg={}", e.getErrorCode(), e.getMessage());
            String errCode = e.getErrorCode() == null ? "" : e.getErrorCode();
            if (errCode.startsWith("AuthFailure") || "UnauthorizedOperation".equals(errCode)) {
                throw ErrorCode.TENCENT_ASR_KEY_MISSING.toException();
            }
            throw ErrorCode.TENCENT_ASR_TASK_FAILED.toException();
        }

        // 2. 轮询任务状态直到完成或失败或超时
        long deadline = t0 + RECOGNIZE_TIMEOUT_MS;
        TaskStatus data = null;
        while (System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(POLL_INTERVAL_MS);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw ErrorCode.AI_PROCESS_FAILED.toException();
            }
            try {
                DescribeTaskStatusRequest statusReq = new DescribeTaskStatusRequest();
                statusReq.setTaskId(taskId);
                DescribeTaskStatusResponse statusResp = client.DescribeTaskStatus(statusReq);
                if (statusResp == null || statusResp.getData() == null) continue;
                data = statusResp.getData();
                Long status = data.getStatus();
                if (status == null) continue;
                long s = status;
                // Status: 0 等待, 1 执行中, 2 成功, 3 失败
                if (s == 2L) break;
                if (s == 3L) {
                    String errMsg = data.getErrorMsg() == null ? "未知错误" : data.getErrorMsg();
                    log.error("[tencent-asr] task {} failed: {}", taskId, errMsg);
                    throw ErrorCode.TENCENT_ASR_TASK_FAILED.toException();
                }
            } catch (TencentCloudSDKException e) {
                log.warn("[tencent-asr] DescribeTaskStatus transient: {}", e.getMessage());
                // 轮询中的瞬时错误,继续等待下一轮
            }
        }

        if (data == null || data.getStatus() == null || data.getStatus().longValue() != 2L) {
            log.error("[tencent-asr] task {} timeout after {}ms", taskId, RECOGNIZE_TIMEOUT_MS);
            throw ErrorCode.TENCENT_ASR_TIMEOUT.toException();
        }

        // 3. 解析结果
        // 诊断日志:打印 API 原始分句情况，排查 ResultDetail 为空的根因
        log.info("[tencent-asr] result taskId={} fullText='{}' resultDetailNull={} resultDetailSize={}",
                taskId,
                data.getResult() == null ? "<null>" : data.getResult().length() > 80
                        ? data.getResult().substring(0, 80) + "…" : data.getResult(),
                data.getResultDetail() == null,
                data.getResultDetail() == null ? -1 : data.getResultDetail().length);

        List<Sentence> sentences = new ArrayList<>();
        if (data.getResultDetail() != null) {
            int idx = 0;
            for (SentenceDetail detail : data.getResultDetail()) {
                if (detail == null) continue;
                Long startMs = detail.getStartMs();
                Long endMs = detail.getEndMs();
                String text = detail.getFinalSentence();
                log.debug("[tencent-asr] sentence[{}] taskId={} start={} end={} text='{}'",
                        idx++, taskId, startMs, endMs,
                        text == null ? "<null>" : text.length() > 60 ? text.substring(0, 60) + "…" : text);
                if (text == null || text.isBlank()) continue;
                // 提取词级时间戳(offsetStartMs/offsetEndMs 相对句子起点)
                List<Word> words = new ArrayList<>();
                if (detail.getWords() != null) {
                    long base = startMs == null ? 0L : startMs;
                    for (var w : detail.getWords()) {
                        if (w == null || w.getWord() == null) continue;
                        long ws = w.getOffsetStartMs() == null ? 0L : w.getOffsetStartMs();
                        long we = w.getOffsetEndMs() == null ? ws : w.getOffsetEndMs();
                        words.add(new Word(w.getWord(), base + ws, base + we));
                    }
                }
                sentences.add(new Sentence(
                        startMs == null ? 0L : startMs,
                        endMs == null ? 0L : endMs,
                        text,
                        1.0,
                        words));
            }
        }

        // 兜底:如果 ResultDetail 空但 Result 有整段文本,至少返回一段
        if (sentences.isEmpty() && data.getResult() != null && !data.getResult().isBlank()) {
            log.warn("[tencent-asr] ResultDetail empty, falling back to fullText taskId={}", taskId);
            sentences.add(new Sentence(0L, 0L, data.getResult(), 1.0));
        }

        long latency = System.currentTimeMillis() - t0;
        log.info("[tencent-asr] recognize ok taskId={} sentences={} latency={}ms",
                taskId, sentences.size(), latency);
        return new RecognizeResult(sentences, latency, data.getResult());
    }

    /** 词级时间戳。 */
    public record Word(String word, long offsetStartMs, long offsetEndMs) {}

    /** 单句识别结果。 */
    public record Sentence(long startMs, long endMs, String text, double confidence, List<Word> words) {
        public Sentence(long startMs, long endMs, String text, double confidence) {
            this(startMs, endMs, text, confidence, List.of());
        }
    }

    /** 整次转写结果。 */
    public record RecognizeResult(List<Sentence> sentences, long latencyMs, String fullText) {}
}
