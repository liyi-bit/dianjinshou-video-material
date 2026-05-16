package com.reels.module.settings.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.reels.common.ErrorCode;
import com.reels.common.tenant.TenantContext;
import com.reels.config.AiInfraProperties;
import com.reels.module.ai.speech.tencent.TencentCloudAsrClient;
import com.reels.module.ai.vision.VisionEngineRegistry;
import com.reels.module.ai.vision.VisionTestResult;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import com.reels.module.settings.dto.AiModelSettingsDTO;
import com.reels.module.settings.dto.SpeechTestRequest;
import com.reels.module.settings.dto.SpeechTestResult;
import com.reels.module.settings.dto.UpdateAiModelSettingsRequest;
import com.reels.module.settings.entity.WorkspaceSettingsJson;
import com.reels.module.settings.entity.WorkspaceSettingsRow;
import com.reels.module.settings.mapper.WorkspaceSettingsMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI 模型设置服务。
 *
 * <p>视觉模型名称（自由输入）存 workspace.settings JSONB 的 aiModel.visionDefaultEngine 字段。
 * 云雾 API Key 存 system_config 表（SystemConfigService 管理），全局生效。
 * ASR 密钥存 workspace.settings JSONB 的 aiModel.speech 子节点。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiModelSettingsService {

    public static final String SPEECH_ENGINE_CODE = "tencent-cloud-asr";
    public static final String MASKED_PREFIX = "••••";

    private final WorkspaceSettingsMapper mapper;
    private final ObjectMapper objectMapper;
    private final VisionEngineRegistry visionEngineRegistry;
    private final TencentCloudAsrClient tencentCloudAsrClient;
    private final AiInfraProperties aiInfraProperties;
    private final SystemConfigService systemConfigService;

    public AiModelSettingsDTO getCurrent() {
        Long wsId = requireWorkspace();
        WorkspaceSettingsRow row = mapper.findByIdForSettings(wsId);
        if (row == null) {
            throw ErrorCode.WORKSPACE_NOT_FOUND.toException();
        }
        WorkspaceSettingsJson json = parseJson(row.getSettingsJson());
        return toDTO(json);
    }

    @Transactional
    public AiModelSettingsDTO update(UpdateAiModelSettingsRequest req) {
        Long wsId = requireWorkspace();
        Long orgId = requireOrg();

        WorkspaceSettingsRow row = mapper.findByIdForSettings(wsId);
        if (row == null) {
            throw ErrorCode.WORKSPACE_NOT_FOUND.toException();
        }

        WorkspaceSettingsJson json = parseJson(row.getSettingsJson());
        WorkspaceSettingsJson.AiModel current = json.getAiModel();
        if (current == null) current = new WorkspaceSettingsJson.AiModel();

        // 语音凭证
        WorkspaceSettingsJson.AiModel.Speech speechOld = current.getSpeech();
        WorkspaceSettingsJson.AiModel.Speech speechNew = new WorkspaceSettingsJson.AiModel.Speech();
        speechNew.setEngine(SPEECH_ENGINE_CODE);
        String reqSecretId = req.getSpeech().getSecretId();
        String reqSecretKey = req.getSpeech().getSecretKey();
        speechNew.setSecretId(isMasked(reqSecretId) && speechOld != null ? speechOld.getSecretId() : reqSecretId);
        speechNew.setSecretKey(isMasked(reqSecretKey) && speechOld != null ? speechOld.getSecretKey() : reqSecretKey);
        current.setSpeech(speechNew);

        // 视觉模型名称（自由输入，不再校验 preset 列表）
        current.setVisionDefaultEngine(req.getVision().getDefaultModel());
        json.setAiModel(current);

        String jsonString;
        try {
            jsonString = objectMapper.writeValueAsString(json);
        } catch (JsonProcessingException e) {
            log.error("[ai-model-settings] serialize failed", e);
            throw ErrorCode.INTERNAL_ERROR.toException();
        }

        int rows = mapper.updateSettings(wsId, orgId, wsId,
                row.getName(), row.getDescription(), jsonString);
        if (rows == 0) throw ErrorCode.WORKSPACE_NOT_FOUND.toException();

        // 云雾 API Key 写入 system_config（非空时才更新）
        String yunwuKey = req.getVision().getYunwuApiKey();
        if (yunwuKey != null && !yunwuKey.isBlank() && !isMasked(yunwuKey)) {
            systemConfigService.setYunwuApiKey(yunwuKey);
            log.info("[ai-model-settings] yunwu api-key updated via system_config");
        }

        // 启用/禁用手动 key 的开关(null=不改)
        Boolean manualEnabled = req.getVision().getYunwuManualKeyEnabled();
        if (manualEnabled != null) {
            systemConfigService.setYunwuManualEnabled(manualEnabled);
            log.info("[ai-model-settings] yunwu manual-key enabled={}", manualEnabled);
        }

        // 脚本生成模型写入 system_config（非空时才更新）
        if (req.getText() != null) {
            String textModel = req.getText().getDefaultModel();
            if (textModel != null && !textModel.isBlank()) {
                systemConfigService.setTextDefaultModel(textModel.trim());
                log.info("[ai-model-settings] text model updated: {}", textModel.trim());
            }
        }

        log.info("[ai-model-settings] updated ws={} visionModel={}", wsId, req.getVision().getDefaultModel());
        return getCurrent();
    }

    public VisionTestResult testVisionModel(String model) {
        return testVisionModel(model, null, null);
    }

    /**
     * 视觉模型测试,允许带入页面未保存的 Key / 开关,实现实时联动。
     * 覆盖参数为 null/空 时回退到 DB 保存值。
     */
    public VisionTestResult testVisionModel(String model, String overrideKey, Boolean overrideManualEnabled) {
        TestKeySpec spec = resolveKeyForTest(overrideKey, overrideManualEnabled);
        if (spec.apiKey() == null || spec.apiKey().isBlank()) {
            return new VisionTestResult(false, spec.missingHint(), 0);
        }
        return visionEngineRegistry.testModel(model, spec.apiKey());
    }

    /**
     * 云雾 API Key 连通测试:调用 GET {baseUrl}/models(OpenAI 兼容端点)。
     * 不消耗 tokens,不依赖具体模型;只验证 key 与 gateway 的可达性。
     */
    public VisionTestResult testYunwuConnectivity() {
        return testYunwuConnectivity(null, null);
    }

    /**
     * 云雾连通测试,允许带入页面未保存的 Key / 开关。
     * 覆盖参数为 null/空 时回退到 DB 保存值。
     */
    public VisionTestResult testYunwuConnectivity(String overrideKey, Boolean overrideManualEnabled) {
        AiInfraProperties.Yunwu yunwu = aiInfraProperties.getYunwu();
        TestKeySpec spec = resolveKeyForTest(overrideKey, overrideManualEnabled);
        String apiKey = spec.apiKey();
        String baseUrl = yunwu != null ? yunwu.getBaseUrl() : null;

        if (apiKey == null || apiKey.isBlank()) {
            return new VisionTestResult(false, spec.missingHint(), 0);
        }
        if (baseUrl == null || baseUrl.isBlank()) {
            return new VisionTestResult(false, "云雾 base URL 未配置(检查 application.yml reels.ai.yunwu.base-url)", 0);
        }

        long t0 = System.currentTimeMillis();
        try {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(8_000);
            factory.setReadTimeout(10_000);

            RestClient client = RestClient.builder()
                    .baseUrl(baseUrl)
                    .defaultHeader("Authorization", "Bearer " + apiKey)
                    .requestFactory(factory)
                    .build();

            String raw = client.get()
                    .uri("/models")
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (req, res) -> {})
                    .body(String.class);

            int latency = (int) (System.currentTimeMillis() - t0);

            if (raw == null || raw.isBlank()) {
                return new VisionTestResult(false, "网关无响应体,可能未通过鉴权", latency);
            }
            JsonNode node = objectMapper.readTree(raw);
            if (node.has("error")) {
                String msg = node.path("error").path("message").asText("鉴权失败");
                return new VisionTestResult(false, "连接失败:" + msg, latency);
            }
            // OpenAI 兼容格式: { "data": [...], "object": "list" } —— 有 data 数组即视为通
            int modelCount = node.has("data") && node.get("data").isArray() ? node.get("data").size() : 0;
            String msg = String.format("连接成功(%s) · 可用模型 %d 个 · 延迟 %d ms", spec.source(), modelCount, latency);
            return new VisionTestResult(true, msg, latency);
        } catch (Exception e) {
            int latency = (int) (System.currentTimeMillis() - t0);
            log.warn("[ai-model-settings] yunwu connectivity test failed: {}", e.getMessage());
            String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            return new VisionTestResult(false, "连接失败:" + msg, latency);
        }
    }

    public VisionTestResult testTextModel(String model) {
        return testTextModel(model, null, null);
    }

    /**
     * 文字模型测试,允许带入页面未保存的 Key / 开关,实现实时联动。
     * 覆盖参数为 null/空 时回退到 DB 保存值。
     */
    public VisionTestResult testTextModel(String model, String overrideKey, Boolean overrideManualEnabled) {
        AiInfraProperties.Yunwu yunwu = aiInfraProperties.getYunwu();
        TestKeySpec spec = resolveKeyForTest(overrideKey, overrideManualEnabled);
        String apiKey = spec.apiKey();
        String baseUrl = yunwu != null ? yunwu.getBaseUrl() : null;
        if (apiKey == null || apiKey.isBlank()) {
            return new VisionTestResult(false, spec.missingHint(), 0);
        }
        // 同 testVisionModel:去掉历史 yunwu- 前缀
        String effectiveModel = visionEngineRegistry.resolveEngineCode(model);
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
            return new VisionTestResult(true, "连接成功，模型 " + effectiveModel + " 可用，延迟 " + latency + " ms", latency);
        } catch (Exception e) {
            int latency = (int) (System.currentTimeMillis() - t0);
            log.warn("[ai-model-settings] test text model={} failed: {}", effectiveModel, e.getMessage());
            String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            return new VisionTestResult(false, "连接失败：" + msg, latency);
        }
    }

    /**
     * 只读（内部用）：返回当前工作区的语音凭证（未脱敏）。
     * 优先级：工作区独立配置 > 全局配置文件兜底。
     */
    public WorkspaceSettingsJson.AiModel.Speech resolveSpeechCredentialsRaw() {
        Long wsId = TenantContext.workspaceId();
        if (wsId != null) {
            try {
                WorkspaceSettingsRow row = mapper.findByIdForSettings(wsId);
                if (row != null) {
                    WorkspaceSettingsJson json = parseJson(row.getSettingsJson());
                    WorkspaceSettingsJson.AiModel am = json.getAiModel();
                    if (am != null) {
                        WorkspaceSettingsJson.AiModel.Speech speech = am.getSpeech();
                        if (speech != null
                                && speech.getSecretId() != null && !speech.getSecretId().isBlank()
                                && speech.getSecretKey() != null && !speech.getSecretKey().isBlank()) {
                            return speech;
                        }
                    }
                }
            } catch (Exception e) {
                log.warn("[ai-model-settings] resolveSpeechCredentialsRaw failed: {}", e.getMessage());
            }
        }
        String globalId = aiInfraProperties.getSpeech().getSecretId();
        String globalKey = aiInfraProperties.getSpeech().getSecretKey();
        if (globalId != null && !globalId.isBlank() && globalKey != null && !globalKey.isBlank()) {
            WorkspaceSettingsJson.AiModel.Speech fallback = new WorkspaceSettingsJson.AiModel.Speech();
            fallback.setEngine(SPEECH_ENGINE_CODE);
            fallback.setSecretId(globalId);
            fallback.setSecretKey(globalKey);
            return fallback;
        }
        return null;
    }

    /** 只读：AI 解析 pipeline 用它拿 workspace 级视觉模型覆盖，失败回退 null。 */
    public String resolveWorkspaceVisionDefault() {
        Long wsId = TenantContext.workspaceId();
        if (wsId == null) return null;
        try {
            WorkspaceSettingsRow row = mapper.findByIdForSettings(wsId);
            if (row == null) return null;
            WorkspaceSettingsJson json = parseJson(row.getSettingsJson());
            WorkspaceSettingsJson.AiModel am = json.getAiModel();
            return am == null ? null : am.getVisionDefaultEngine();
        } catch (Exception e) {
            log.warn("[ai-model-settings] resolveWorkspaceVisionDefault failed: {}", e.getMessage());
            return null;
        }
    }

    public SpeechTestResult testSpeechCredentials(SpeechTestRequest req) {
        String secretId = req.getSecretId();
        String secretKey = req.getSecretKey();
        if (isMasked(secretId) || isMasked(secretKey)) {
            WorkspaceSettingsRow row = mapper.findByIdForSettings(requireWorkspace());
            WorkspaceSettingsJson.AiModel am = parseJson(row.getSettingsJson()).getAiModel();
            if (am != null && am.getSpeech() != null) {
                if (isMasked(secretId)) secretId = am.getSpeech().getSecretId();
                if (isMasked(secretKey)) secretKey = am.getSpeech().getSecretKey();
            }
        }
        TencentCloudAsrClient.TestResult r = tencentCloudAsrClient.testCredentials(secretId, secretKey);
        return new SpeechTestResult(r.ok(), r.message());
    }

    // ===== 工具方法 =====

    private WorkspaceSettingsJson parseJson(String s) {
        try {
            return (s == null || s.isBlank())
                    ? new WorkspaceSettingsJson()
                    : objectMapper.readValue(s, WorkspaceSettingsJson.class);
        } catch (Exception e) {
            log.warn("[ai-model-settings] parse json failed: {}", e.getMessage());
            return new WorkspaceSettingsJson();
        }
    }

    private AiModelSettingsDTO toDTO(WorkspaceSettingsJson json) {
        AiModelSettingsDTO dto = new AiModelSettingsDTO();

        // 语音
        AiModelSettingsDTO.SpeechDTO speechDTO = new AiModelSettingsDTO.SpeechDTO();
        speechDTO.setEngine(SPEECH_ENGINE_CODE);
        WorkspaceSettingsJson.AiModel am = json.getAiModel();
        WorkspaceSettingsJson.AiModel.Speech speech = am == null ? null : am.getSpeech();
        String sid = speech == null ? null : speech.getSecretId();
        String sk = speech == null ? null : speech.getSecretKey();
        speechDTO.setSecretId(maskSecretId(sid));
        speechDTO.setSecretKey(maskSecretKey(sk));
        speechDTO.setAvailable(sid != null && !sid.isBlank() && sk != null && !sk.isBlank());
        dto.setSpeech(speechDTO);

        // 视觉
        AiModelSettingsDTO.VisionDTO visionDTO = new AiModelSettingsDTO.VisionDTO();
        String visionModel = am == null ? null : am.getVisionDefaultEngine();
        // 统一走 resolveEngineCode:去掉历史遗留的 yunwu- 前缀,保证前端 form + 后续测试/分析拿到的是干净值
        visionModel = visionEngineRegistry.resolveEngineCode(visionModel);
        visionDTO.setDefaultModel(visionModel);

        // yunwuApiKeyConfigured 始终反映「DB 原始值是否设置」,不受开关影响,让前端能看到"有值但未启用"
        visionDTO.setYunwuApiKeyConfigured(systemConfigService.getYunwuApiKey().isPresent());
        visionDTO.setYunwuBaseUrl(aiInfraProperties.getYunwu().getBaseUrl());
        visionDTO.setYunwuManualKeyEnabled(systemConfigService.isYunwuManualEnabled());
        dto.setVision(visionDTO);

        // 脚本生成模型
        AiModelSettingsDTO.TextDTO textDTO = new AiModelSettingsDTO.TextDTO();
        textDTO.setDefaultModel(systemConfigService.getTextDefaultModel());
        dto.setText(textDTO);

        return dto;
    }

    private String maskSecretId(String raw) {
        if (raw == null || raw.isBlank()) return "";
        if (raw.length() <= 10) return MASKED_PREFIX;
        return raw.substring(0, 6) + "••••" + raw.substring(raw.length() - 4);
    }

    private String maskSecretKey(String raw) {
        if (raw == null || raw.isBlank()) return "";
        if (raw.length() <= 4) return MASKED_PREFIX;
        return "••••••••" + raw.substring(raw.length() - 4);
    }

    private boolean isMasked(String v) {
        return v != null && v.contains(MASKED_PREFIX);
    }

    /**
     * 测试场景下的 Key 解析结果。
     * 同时携带 Key 来源描述与"无 Key 时给用户的提示",方便测试方法直接渲染消息。
     */
    private record TestKeySpec(String apiKey, String source, String missingHint) {}

    /**
     * 解析"测试用"的有效 Key,实时联动表单输入,不写库。
     *
     * <p>规则:
     * <ol>
     *   <li>页面输入了非脱敏 Key → 直接用,source="页面输入 Key"</li>
     *   <li>否则:页面开关 = false(显式关闭) → 强制 env Key</li>
     *   <li>否则:用 DB 保存的手动 Key,DB 空再回退 env</li>
     * </ol>
     * 返回的 missingHint 用于 Key 仍为空时的提示语。</p>
     */
    private TestKeySpec resolveKeyForTest(String overrideKey, Boolean overrideManualEnabled) {
        String trimmed = overrideKey == null ? null : overrideKey.trim();
        boolean hasOverrideKey = trimmed != null && !trimmed.isEmpty() && !isMasked(trimmed);
        boolean manualEnabled = overrideManualEnabled != null
                ? overrideManualEnabled
                : systemConfigService.isYunwuManualEnabled();
        String envKey = aiInfraProperties.getYunwu() != null ? aiInfraProperties.getYunwu().getApiKey() : null;

        // 开关关闭 → 一律走 env/yml 配置文件,忽略页面输入
        if (!manualEnabled) {
            String hint = (envKey == null || envKey.isBlank())
                    ? "当前已关闭「启用手动 Key」,服务器 env 中也未配置 Key。请打开开关或在服务器 env 中配置"
                    : "服务器 env Key 未配置";
            return new TestKeySpec(envKey, "服务器 env Key", hint);
        }
        if (hasOverrideKey) {
            // 开关打开 + 页面输入了新 Key → 以"测当前输入"为优先
            return new TestKeySpec(trimmed, "页面输入 Key", "API Key 不能为空");
        }
        String dbKey = systemConfigService.getYunwuApiKey().filter(k -> !k.isBlank()).orElse(null);
        if (dbKey != null) {
            return new TestKeySpec(dbKey, "已保存的手动 Key", "云雾 API Key 未配置");
        }
        String hint = (envKey == null || envKey.isBlank())
                ? "云雾 API Key 未配置。请填写 API Key 或在服务器 env 中配置"
                : "云雾 API Key 未配置";
        return new TestKeySpec(envKey, "服务器 env Key", hint);
    }

    private Long requireOrg() {
        Long orgId = TenantContext.orgId();
        if (orgId == null) throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        return orgId;
    }

    private Long requireWorkspace() {
        Long wsId = TenantContext.workspaceId();
        if (wsId == null) throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        return wsId;
    }
}
