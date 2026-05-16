package com.reels.module.ai.vision;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.reels.common.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * OpenAI 兼容格式文本生成 HTTP 客户端 · M3 脚本生成。
 *
 * <p>和 {@link OpenAiCompatibleVisionClient} 同源,共用 baseUrl/apiKey/model 三元组,
 * 区别在于只发 text messages,没有 image_url。专门给 {@code qwen-max} 文本模型用,
 * 后续接 GPT-4o-text / Claude 也是切 baseUrl 即可。</p>
 */
@Slf4j
@Component
public class OpenAiCompatibleTextClient {

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 调用一次文本补全。要求模型返回纯 JSON 对象。
     *
     * @return choices[0].message.content 原文(可能带 ```json 围栏,调用方自行 strip)。
     */
    public TextResult complete(String baseUrl,
                               String apiKey,
                               String model,
                               String systemPrompt,
                               String userPrompt) {
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("[text/openai] api key missing baseUrl={} model={}", baseUrl, model);
            throw ErrorCode.DASHSCOPE_KEY_MISSING.toException();
        }

        long t0 = System.currentTimeMillis();
        log.info("[text/openai] complete start: baseUrl={} model={} sysLen={} usrLen={} keyMask={}",
                baseUrl, model,
                systemPrompt == null ? 0 : systemPrompt.length(),
                userPrompt == null ? 0 : userPrompt.length(),
                mask(apiKey));

        ObjectNode payload = buildPayload(model, systemPrompt, userPrompt);

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(180_000);

        RestClient client = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .requestFactory(factory)
                .build();

        String rawResponse;
        try {
            rawResponse = client.post()
                    .uri("/chat/completions")
                    .body(payload)
                    .retrieve()
                    .body(String.class);
        } catch (ResourceAccessException timeoutEx) {
            log.error("[text/openai] http timeout baseUrl={} model={}", baseUrl, model, timeoutEx);
            throw ErrorCode.SCRIPT_AI_GEN_TIMEOUT.toException();
        } catch (RestClientException e) {
            log.error("[text/openai] http call failed baseUrl={} model={}", baseUrl, model, e);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }

        long latency = System.currentTimeMillis() - t0;
        if (rawResponse == null || rawResponse.isBlank()) {
            log.error("[text/openai] empty response baseUrl={} model={}", baseUrl, model);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }

        return parseResponse(rawResponse, model, latency);
    }

    private ObjectNode buildPayload(String model, String systemPrompt, String userPrompt) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("model", model);
        root.put("temperature", 0.6);
        root.put("max_tokens", 8000);
        // 约束模型必须返回合法 JSON 对象。对不支持 response_format 的网关是无害字段,
        // 不支持会被 yunwu 忽略,我们仍然靠 system prompt 强约束纯 JSON 输出 + 调用方 stripFence 兜底。
        ObjectNode format = root.putObject("response_format");
        format.put("type", "json_object");

        ArrayNode messages = root.putArray("messages");
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            ObjectNode sys = messages.addObject();
            sys.put("role", "system");
            sys.put("content", systemPrompt);
        }
        ObjectNode user = messages.addObject();
        user.put("role", "user");
        user.put("content", userPrompt == null ? "" : userPrompt);

        return root;
    }

    private TextResult parseResponse(String rawResponse, String model, long latencyMs) {
        try {
            JsonNode root = objectMapper.readTree(rawResponse);
            int totalTokens = root.path("usage").path("total_tokens").asInt(0);
            JsonNode choices = root.path("choices");
            if (!choices.isArray() || choices.isEmpty()) {
                log.warn("[text/openai] no choices in response model={}", model);
                throw ErrorCode.AI_PROCESS_FAILED.toException();
            }
            String contentText = choices.get(0).path("message").path("content").asText("");
            log.info("[text/openai] complete done: model={} latencyMs={} tokens={} respLen={}",
                    model, latencyMs, totalTokens, contentText.length());

            TextResult r = new TextResult();
            r.content = contentText;
            r.totalTokens = totalTokens;
            r.latencyMs = latencyMs;
            r.model = model;
            return r;
        } catch (Exception e) {
            log.error("[text/openai] parse failure model={}", model, e);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
    }

    private static String mask(String key) {
        if (key == null || key.length() < 8) return "***";
        return key.substring(0, 4) + "***" + key.substring(key.length() - 4);
    }

    /** 文本调用返回结果。字段故意用 public 暴露,避免大量 getter 样板。 */
    public static class TextResult {
        public String content;
        public int totalTokens;
        public long latencyMs;
        public String model;
    }
}
