package com.reels.module.ai.vision;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.reels.common.ErrorCode;
import com.reels.config.AiInfraProperties;
import com.reels.module.settings.service.SystemConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * 视觉分析引擎注册表（简化版）。
 *
 * <p>移除 preset 列表机制，改为自由模型名称模式：
 * 用户可输入任意云雾(yunwu.ai)支持的模型名，后端直接使用。
 * API Key 优先读 system_config 表（超管配置页写入），回退 yml 兜底。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VisionEngineRegistry {

    public static final String CODE_STUB = "stub";

    private final AiInfraProperties aiInfraProperties;
    private final OpenAiCompatibleVisionClient openAiClient;
    private final SystemConfigService systemConfigService;
    private final ObjectMapper objectMapper;

    /**
     * 优先读 system_config DB(受"手动 key 启用"开关控制),关闭或未配时回退到 yml/env。
     */
    public String resolveApiKey() {
        return systemConfigService.getEffectiveYunwuApiKey()
                .filter(k -> !k.isBlank())
                .orElse(aiInfraProperties.getYunwu().getApiKey());
    }

    /**
     * 解析最终使用的模型名称。
     * <ul>
     *   <li>非空字符串 → 直接使用（兼容旧 yunwu-xxx 格式：自动去掉 "yunwu-" 前缀）</li>
     *   <li>空/null → 读 yml 默认值</li>
     * </ul>
     */
    public String resolveEngineCode(String requested) {
        if (requested != null && !requested.isBlank()) {
            return stripLegacyPrefix(requested);
        }
        String def = aiInfraProperties.getVision().getDefaultEngine();
        return def != null ? stripLegacyPrefix(def) : "qwen-vl-max-latest";
    }

    /** 实际执行视觉分析（关键帧 base64 模式）。 */
    public VisionResult analyze(String engineCode, List<String> framesBase64, String prompt) {
        if (CODE_STUB.equals(engineCode)) {
            return stubResult(framesBase64);
        }
        String model = resolveEngineCode(engineCode);
        String apiKey = resolveApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("[vision-registry] yunwu api-key not configured, model={}", model);
            throw ErrorCode.DASHSCOPE_KEY_MISSING.toException();
        }
        return openAiClient.analyze(
                aiInfraProperties.getYunwu().getBaseUrl(),
                apiKey,
                model,
                framesBase64,
                prompt);
    }

    /** URL 模式：直接传视频 presigned URL，跳过本地提帧。 */
    public VisionResult analyzeByUrl(String engineCode, String videoUrl, float fps, String prompt) {
        if (CODE_STUB.equals(engineCode)) {
            return stubResult(null);
        }
        String model = resolveEngineCode(engineCode);
        String apiKey = resolveApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw ErrorCode.DASHSCOPE_KEY_MISSING.toException();
        }
        return openAiClient.analyzeByUrl(
                aiInfraProperties.getYunwu().getBaseUrl(),
                apiKey,
                model,
                videoUrl, fps, prompt);
    }

    /**
     * 测试指定模型是否可连通。
     * 发送一条最小文本 completion 请求（max_tokens=1），验证 API Key 和模型有效性。
     */
    public VisionTestResult testModel(String model) {
        return testModel(model, resolveApiKey());
    }

    /**
     * 测试时可指定临时 API Key(不落库)。
     * 允许前端把"用户刚敲进输入框但还没保存"的 Key 带入测试,实现实时联动。
     * 传 null/blank 则按保存值解析。
     */
    public VisionTestResult testModel(String model, String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            return new VisionTestResult(false, "yunwu API Key 未配置，请先保存 API Key 后再测试", 0);
        }
        // 与 analyze() / analyzeByUrl() 保持一致:去掉历史遗留的 yunwu- 前缀,
        // 避免把 yunwu-qwen-vl-max 这种 legacy code 直接发到网关导致"无可用渠道"
        String effectiveModel = resolveEngineCode(model);
        String baseUrl = aiInfraProperties.getYunwu().getBaseUrl();
        long t0 = System.currentTimeMillis();
        try {
            ObjectNode payload = objectMapper.createObjectNode();
            payload.put("model", effectiveModel);
            payload.putArray("messages")
                    .addObject()
                    .put("role", "user")
                    .put("content", "hi");
            payload.put("max_tokens", 1);

            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(8_000);
            factory.setReadTimeout(15_000);

            RestClient client = RestClient.builder()
                    .baseUrl(baseUrl)
                    .defaultHeader("Authorization", "Bearer " + apiKey)
                    .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                    .requestFactory(factory)
                    .build();

            // onStatus 抑制 4xx/5xx 自动抛异常，让我们直接读 body 并解析 error 字段
            String raw = client.post()
                    .uri("/chat/completions")
                    .body(payload)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (req, res) -> {})
                    .body(String.class);

            int latency = (int) (System.currentTimeMillis() - t0);
            JsonNode node = objectMapper.readTree(raw);
            if (node.has("error")) {
                String msg = node.path("error").path("message").asText("API 返回错误");
                return new VisionTestResult(false, msg, latency);
            }
            return new VisionTestResult(true,
                    "连接成功，模型 " + effectiveModel + " 可用，延迟 " + latency + " ms",
                    latency);
        } catch (Exception e) {
            int latency = (int) (System.currentTimeMillis() - t0);
            log.warn("[vision-registry] test model={} failed: {}", effectiveModel, e.getMessage());
            return new VisionTestResult(false, "连接失败：" + e.getMessage(), latency);
        }
    }

    private VisionResult stubResult(List<String> framesBase64) {
        int frames = framesBase64 == null ? 0 : framesBase64.size();
        log.info("[vision-registry/stub] returning canned result, frames={}", frames);
        VisionResult r = new VisionResult();
        r.setTitle("[stub] 示例视频");
        r.setSummary("Stub vision engine · 不发真实 HTTP 请求，返回固定假标签。");
        r.setTags(List.of("stub-tag-1", "stub-tag-2", "stub-tag-3"));
        r.setScene("unknown");
        r.setMood("neutral");
        r.setHasPerson(false);
        r.setVideoType("unknown");
        r.setRawResponse("{\"engine\":\"stub\",\"frames\":" + frames + "}");
        r.setCostMeta("{\"tokens\":0,\"latency_ms\":0,\"model\":\"stub\",\"stub\":true}");
        return r;
    }

    /** 兼容旧 yunwu-xxx 格式 code：去掉 "yunwu-" 前缀。 */
    private static String stripLegacyPrefix(String code) {
        return code.startsWith("yunwu-") ? code.substring("yunwu-".length()) : code;
    }
}
