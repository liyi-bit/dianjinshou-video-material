package com.reels.module.script.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.reels.common.ErrorCode;
import com.reels.common.PageResult;
import com.reels.common.tenant.TenantContext;
import com.reels.config.AiInfraProperties;
import com.reels.module.ai.vision.OpenAiCompatibleTextClient;
import com.reels.module.asset.mapper.AssetMapper;
import com.reels.module.settings.service.SystemConfigService;
import com.reels.module.script.dto.CreateScriptRequest;
import com.reels.module.script.dto.FromTemplateRequest;
import com.reels.module.script.dto.SaveResponseDTO;
import com.reels.module.script.dto.ScriptDetailDTO;
import com.reels.module.script.dto.ScriptDraftGenerateRequest;
import com.reels.module.script.dto.ScriptListItemDTO;
import com.reels.module.script.dto.ScriptListQuery;
import com.reels.module.script.dto.ScriptVersionDetailDTO;
import com.reels.module.script.dto.ScriptVersionListItemDTO;
import com.reels.module.script.dto.SubmitReviewRequest;
import com.reels.module.script.dto.SubmitReviewResponseDTO;
import com.reels.module.script.dto.UpdateScriptRequest;
import com.reels.module.review.service.ReviewService;
import com.reels.module.script.entity.ScriptRow;
import com.reels.module.script.entity.ScriptVersionRow;
import com.reels.module.script.mapper.ScriptMapper;
import com.reels.module.script.mapper.ScriptVersionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScriptService {

    private static final Set<String> SORT_WHITELIST = Set.of(
        "updatedAt:desc", "updatedAt:asc",
        "createdAt:desc", "createdAt:asc",
        "title:asc", "title:desc"
    );
    private static final Set<String> DELETABLE_STATUS = Set.of("draft", "rejected");
    private static final Set<String> EDITABLE_STATUS  = Set.of("draft", "rejected", "conditional");
    private static final int MAX_VERSION_LENGTH = 20;
    private static final SecureRandom RAND = new SecureRandom();
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private final ScriptMapper scriptMapper;
    private final ScriptVersionMapper versionMapper;
    private final ScriptTemplateRegistry templateRegistry;
    private final ObjectMapper objectMapper;
    private final ReviewService reviewService;   // M2-007 submit-review 补全
    private final ScriptContextPacker contextPacker;           // M3 AI 生成
    private final OpenAiCompatibleTextClient textClient;       // M3 AI 生成
    private final AiInfraProperties aiInfraProperties;         // M3 AI 生成
    private final SystemConfigService systemConfigService;     // M3 AI 生成（动态模型名）
    private final AssetMapper assetMapper;                     // M3 AI 生成租户校验

    // ---------- list / detail ----------

    public PageResult<ScriptListItemDTO> list(ScriptListQuery q) {
        requireContext();
        int page = q.getPage() == null || q.getPage() < 1 ? 1 : q.getPage();
        int size = q.getSize() == null || q.getSize() < 1 ? 30 : Math.min(q.getSize(), 200);
        int offset = (page - 1) * size;
        String sort = q.getSort() != null && SORT_WHITELIST.contains(q.getSort()) ? q.getSort() : "updatedAt:desc";

        String keyword = trimOrNull(q.getKeyword());
        String status = trimOrNull(q.getStatus());
        String category = trimOrNull(q.getCategory());

        long total = scriptMapper.countByQuery(status, q.getCreatorId(), category, keyword, q.getCreatedAfter(), q.getCreatedBefore());
        List<ScriptRow> rows = scriptMapper.listByQuery(
            status, q.getCreatorId(), category, keyword, q.getCreatedAfter(), q.getCreatedBefore(), sort, offset, size);

        List<ScriptListItemDTO> items = rows.stream().map(this::toListItem).toList();
        return PageResult.of(items, total, page, size);
    }

    public ScriptDetailDTO getDetail(Long id) {
        requireContext();
        ScriptRow row = loadScriptOr404(id);
        return toDetail(row);
    }

    // ---------- AI 生成（M3 实装）----------

    /**
     * M3 · 脚本生成预检 —— 查单条素材有没有可喂给 LLM 的上下文数据。
     * 前端 {@code AiGenerateScriptDialog} 打开时调一次,根据返回的三个 flag
     * 显示 chips 并决定是否允许提交。
     */
    public ScriptContextPacker.Preflight preflight(Long assetId) {
        requireContext();
        if (assetMapper.findIdInTenant(assetId) == null) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }
        return contextPacker.preflight(assetId);
    }

    /**
     * M3 · 从 AI 解析结果生成脚本草稿。
     *
     * <p>流程:
     * <ol>
     *   <li>校验入参(当前只支持 single_asset,多素材留 M4)</li>
     *   <li>租户内确认 asset 存在</li>
     *   <li>{@link ScriptContextPacker} 聚合 P1/P2/爆点数据</li>
     *   <li>按字符预算分层塞 prompt,调 qwen-max 文本补全</li>
     *   <li>解析返回的 JSON → shots 数组,校验非空/单调</li>
     *   <li>dryRun=true 只返回 shots 不落库;否则 insert script 记录</li>
     * </ol>
     */
    @Transactional
    public ScriptDetailDTO generateFromAiParse(ScriptDraftGenerateRequest req) {
        requireContext();
        if (req.getSourceType() == ScriptDraftGenerateRequest.SourceType.free_description) {
            return generateFromDescription(req);
        }
        if (req.getSourceType() != ScriptDraftGenerateRequest.SourceType.single_asset) {
            throw ErrorCode.SCRIPT_AI_GEN_MULTI_NOT_SUPPORTED.toException();
        }
        if (req.getAssetIds() == null || req.getAssetIds().size() != 1) {
            throw ErrorCode.SCRIPT_AI_GEN_MULTI_NOT_SUPPORTED.toException();
        }

        Long assetId;
        try {
            assetId = Long.parseLong(req.getAssetIds().get(0));
        } catch (NumberFormatException e) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        if (assetMapper.findIdInTenant(assetId) == null) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }

        ScriptContextPacker.ScriptContext ctx = contextPacker.pack(assetId);
        if (!ctx.hasAny()) {
            throw ErrorCode.SCRIPT_AI_GEN_NO_CONTEXT.toException();
        }

        int totalSec = req.getTargetDuration() != null && req.getTargetDuration() > 0 ? req.getTargetDuration() : 60;
        int shotCount = ScriptGeneratePrompt.computeShotCount(totalSec);
        String systemPrompt = ScriptGeneratePrompt.buildSystem(shotCount);
        String userPrompt = ScriptGeneratePrompt.buildUser(
                ctx,
                req.getTargetDuration(),
                req.getStyle(),
                req.getPrompt());
        log.info("[script.generateFromAiParse] request assetId={} targetDuration={} requestedShotCount={} sysPromptLen={} userPromptLen={}",
                assetId, totalSec, shotCount, systemPrompt.length(), userPrompt.length());

        AiInfraProperties.Yunwu yunwu = aiInfraProperties.getYunwu();
        if (yunwu == null || yunwu.getApiKey() == null || yunwu.getApiKey().isBlank()) {
            throw ErrorCode.DASHSCOPE_KEY_MISSING.toException();
        }

        String textModel = systemConfigService.getTextDefaultModel();
        OpenAiCompatibleTextClient.TextResult textResult =
                textClient.complete(yunwu.getBaseUrl(), yunwu.getApiKey(), textModel,
                        systemPrompt, userPrompt);

        ArrayNode shots = parseShotsFromModelOutput(textResult.content);
        if (shots.isEmpty()) {
            log.warn("[script.generateFromAiParse] parsed 0 shots from model output. assetId={} rawLen={}",
                    assetId, textResult.content == null ? 0 : textResult.content.length());
            throw ErrorCode.SCRIPT_AI_GEN_PARSE_FAILED.toException();
        }
        // 数量校验：解析结果明显少于用户选择的分镜数时拒绝落库（模型偷懒/只写了 1 个的场景）
        int minAcceptable = Math.max(1, shotCount / 2);
        if (shots.size() < minAcceptable) {
            log.warn("[script.generateFromAiParse] reject: requested={} parsed={} minAcceptable={} assetId={} —— 模型未按要求输出足够分镜,让用户重试",
                    shotCount, shots.size(), minAcceptable, assetId);
            throw ErrorCode.SCRIPT_AI_GEN_PARSE_FAILED.toException();
        }
        if (shots.size() < shotCount) {
            log.warn("[script.generateFromAiParse] ⚠ shotCount mismatch (tolerated): requested={} parsed={} assetId={}",
                    shotCount, shots.size(), assetId);
        }

        // dry-run: 只返回 shots,不落库
        if (Boolean.TRUE.equals(req.getDryRun())) {
            ScriptDetailDTO dryDto = new ScriptDetailDTO();
            dryDto.setTitle("AI 脚本草稿(未落库)");
            dryDto.setStatus("draft");
            dryDto.setShots(shots);
            dryDto.setShotCount(shots.size());
            Aggregate agg = aggregate(shots);
            dryDto.setWordCount(agg.wordCount);
            dryDto.setTotalDuration(agg.totalDuration);
            return dryDto;
        }

        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        Long uid = TenantContext.userId();
        Aggregate agg = aggregate(shots);

        ScriptRow row = new ScriptRow();
        row.setScriptId(generateScriptId());
        row.setOrgId(orgId);
        row.setWorkspaceId(wsId);
        row.setTitle(req.getScriptName() != null && !req.getScriptName().isBlank()
                ? req.getScriptName()
                : "AI 脚本草稿 · 素材 #" + assetId);
        row.setStatus("draft");
        row.setCategory(req.getStyle());
        row.setTemplateKey(req.getTemplateKey());
        row.setCurrentVersion("v1.0");
        row.setShotsJson(shots.toString());
        row.setShotCount(agg.shotCount);
        row.setWordCount(agg.wordCount);
        row.setTotalDuration(agg.totalDuration);
        row.setCreatedBy(uid);

        scriptMapper.insert(row);
        ScriptRow fresh = scriptMapper.findById(row.getId());

        log.info("[script.generateFromAiParse] ok scriptId={} asset={} shots={} tokens={} latencyMs={}",
                fresh.getScriptId(), assetId, agg.shotCount,
                textResult.totalTokens, textResult.latencyMs);
        return toDetail(fresh);
    }

    /**
     * 把模型返回的 content 转成 shots ArrayNode。
     * <p>容错:剥 markdown 围栏 → 尝试整体 readTree → 失败时在字符串里定位第一个 {{}} 再试。</p>
     */
    private ArrayNode parseShotsFromModelOutput(String raw) {
        if (raw == null || raw.isBlank()) {
            log.warn("[script.parseShots] raw empty or null");
            return objectMapper.createArrayNode();
        }
        String cleaned = stripMarkdownFence(raw);
        log.info("[script.parseShots] raw len={} preview(head 500)={}",
                cleaned.length(),
                cleaned.length() > 500 ? cleaned.substring(0, 500) + "..." : cleaned);

        JsonNode root;
        try {
            root = objectMapper.readTree(cleaned);
        } catch (Exception e) {
            int lo = cleaned.indexOf('{');
            int hi = cleaned.lastIndexOf('}');
            if (lo >= 0 && hi > lo) {
                try {
                    root = objectMapper.readTree(cleaned.substring(lo, hi + 1));
                    log.warn("[script.parseShots] primary readTree failed, fallback slice-from-brace succeeded. err={}", e.getMessage());
                } catch (Exception e2) {
                    log.warn("[script.parseShots] json parse failed twice: {}", e2.getMessage());
                    return objectMapper.createArrayNode();
                }
            } else {
                log.warn("[script.parseShots] model output not json, preview: {}",
                        cleaned.length() > 200 ? cleaned.substring(0, 200) + "..." : cleaned);
                return objectMapper.createArrayNode();
            }
        }

        JsonNode shotsNode = root.path("shots");
        if (!shotsNode.isArray()) {
            log.warn("[script.parseShots] shots field missing or not array, rootNodeType={} keys={}",
                    root.getNodeType(),
                    root.isObject() ? iterableToString(root.fieldNames()) : "-");
            return objectMapper.createArrayNode();
        }
        if (shotsNode.isEmpty()) {
            log.warn("[script.parseShots] shots array is empty");
            return objectMapper.createArrayNode();
        }

        int rawShotCount = shotsNode.size();
        int skippedNonObject = 0;
        int skippedEmptyText = 0;

        ArrayNode out = objectMapper.createArrayNode();
        int idx = 1;
        int shotIdx = 0;
        for (JsonNode shot : shotsNode) {
            shotIdx++;
            if (!shot.isObject()) {
                skippedNonObject++;
                log.warn("[script.parseShots] skip shot#{} non-object: {}", shotIdx, shot);
                continue;
            }
            // 校验至少有 visual 或 voiceover
            String visual = shot.path("visual").asText("");
            String voiceover = shot.path("voiceover").asText("");
            if (visual.isBlank() && voiceover.isBlank()) {
                skippedEmptyText++;
                log.warn("[script.parseShots] skip shot#{} empty visual+voiceover. keys={}",
                        shotIdx, iterableToString(shot.fieldNames()));
                continue;
            }

            // 强制规范 index 从 1 递增
            com.fasterxml.jackson.databind.node.ObjectNode normalized =
                    (com.fasterxml.jackson.databind.node.ObjectNode) shot.deepCopy();
            normalized.put("index", idx++);
            // 保证 assetRefs 是数组(模型可能省略)
            if (!normalized.has("assetRefs") || !normalized.get("assetRefs").isArray()) {
                normalized.putArray("assetRefs");
            }
            // 保证 params 对象存在且必填字段齐全(模型可能省略)
            ensureParams(normalized);
            out.add(normalized);
        }

        log.info("[script.parseShots] done rawShots={} parsed={} skippedNonObject={} skippedEmptyText={}",
                rawShotCount, out.size(), skippedNonObject, skippedEmptyText);
        if (out.size() < rawShotCount) {
            log.warn("[script.parseShots] ⚠ parsed count {} < raw count {}. raw shots preview: {}",
                    out.size(), rawShotCount,
                    shotsNode.toString().length() > 1500
                            ? shotsNode.toString().substring(0, 1500) + "..."
                            : shotsNode.toString());
        }
        return out;
    }

    private static String iterableToString(java.util.Iterator<String> it) {
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        while (it.hasNext()) {
            if (!first) sb.append(",");
            sb.append(it.next());
            first = false;
        }
        return sb.append("]").toString();
    }

    private static final java.util.Set<String> VALID_SCENES =
            java.util.Set.of("wide", "medium", "closeup", "extreme_closeup");
    private static final java.util.Set<String> VALID_CAMERAS =
            java.util.Set.of("static", "pan", "zoom_in", "zoom_out", "dolly", "handheld");

    /**
     * 规范化单条 shot 的参数字段,最终产物保证是**嵌套 params 结构**(下游持久化和前端契约要求)。
     *
     * <p><b>2026-04-17 重构</b>:现在的 prompt 让模型返回**扁平 shot**
     * (duration/scene/camera 等直接在 shot 顶层),这里负责把它们重新收拢到 {@code shot.params}。
     * 仍然兼容三种历史形态:</p>
     * <ul>
     *   <li>扁平(新标准):{@code {"duration":8,"scene":"wide","camera":"static"}} 直接在 shot 顶层</li>
     *   <li>嵌套(旧 prompt):{@code {"params":{"duration":8,...}}}</li>
     *   <li>错位(qwen bug):{@code {"params":"duration","scene":"wide"}} —— 混合态</li>
     * </ul>
     * 最终产出统一为嵌套 {@code shot.params:{duration, scene, camera, sfx, props}}。
     */
    private static void ensureParams(com.fasterxml.jackson.databind.node.ObjectNode shot) {
        JsonNode paramsNode = shot.get("params");
        com.fasterxml.jackson.databind.node.ObjectNode params;
        if (paramsNode != null && paramsNode.isObject()) {
            params = (com.fasterxml.jackson.databind.node.ObjectNode) paramsNode;
        } else {
            // 移除非对象的 params(比如被 qwen 错位成 "params":"duration"),然后新建
            shot.remove("params");
            params = shot.putObject("params");
        }

        // 把扁平字段从 shot 顶层捞回 params,并从顶层移除(避免前端同时读到两份)
        liftFieldToParams(shot, params, "duration");
        liftFieldToParams(shot, params, "scene");
        liftFieldToParams(shot, params, "camera");
        liftFieldToParams(shot, params, "sfx");
        liftFieldToParams(shot, params, "props");

        // duration:确保是整数 > 0,否则从 timeRange 推算,再不行默认 8
        int durationVal = params.path("duration").asInt(0);
        if (durationVal <= 0) {
            int dur = inferDurationFromTimeRange(shot.path("timeRange").asText(""));
            params.put("duration", dur > 0 ? dur : 8);
        }

        // scene:校验枚举值,无效默认 medium
        String scene = params.path("scene").asText("");
        if (!VALID_SCENES.contains(scene)) {
            params.put("scene", "medium");
        }

        // camera:校验枚举值,无效默认 static
        String camera = params.path("camera").asText("");
        if (!VALID_CAMERAS.contains(camera)) {
            params.put("camera", "static");
        }

        // sfx / props 保底空串
        if (!params.has("sfx") || !params.get("sfx").isTextual()) params.put("sfx", "");
        if (!params.has("props") || !params.get("props").isTextual()) params.put("props", "");
    }

    /** 如果 shot 顶层有 key 字段而 params 内没有,把它搬到 params;无论搬没搬都从 shot 顶层删除(避免重复)。 */
    private static void liftFieldToParams(com.fasterxml.jackson.databind.node.ObjectNode shot,
                                          com.fasterxml.jackson.databind.node.ObjectNode params,
                                          String key) {
        JsonNode topVal = shot.get(key);
        if (topVal != null) {
            if (!params.has(key) || params.get(key).isNull()) {
                params.set(key, topVal);
            }
            shot.remove(key);
        }
    }

    /** 从 "00:00-00:08" 格式的 timeRange 推算时长秒数。 */
    private static int inferDurationFromTimeRange(String timeRange) {
        if (timeRange == null || timeRange.isBlank()) return 0;
        String[] parts = timeRange.split("-");
        if (parts.length != 2) return 0;
        try {
            int startSec = parseTimeToSeconds(parts[0].trim());
            int endSec = parseTimeToSeconds(parts[1].trim());
            return endSec > startSec ? endSec - startSec : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private static int parseTimeToSeconds(String mmss) {
        String[] p = mmss.split(":");
        if (p.length == 2) return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
        if (p.length == 3) return Integer.parseInt(p[0]) * 3600 + Integer.parseInt(p[1]) * 60 + Integer.parseInt(p[2]);
        return 0;
    }

    private static String stripMarkdownFence(String text) {
        if (text == null) return "";
        String t = text.trim();
        if (t.startsWith("```")) {
            int firstNl = t.indexOf('\n');
            int lastFence = t.lastIndexOf("```");
            if (firstNl > 0 && lastFence > firstNl) {
                return t.substring(firstNl + 1, lastFence).trim();
            }
        }
        return t;
    }

    // ---------- create ----------

    @Transactional
    public ScriptDetailDTO createEmpty(CreateScriptRequest req) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        Long uid = TenantContext.userId();

        ArrayNode emptyShots = objectMapper.createArrayNode();
        ScriptRow row = new ScriptRow();
        row.setScriptId(generateScriptId());
        row.setOrgId(orgId);
        row.setWorkspaceId(wsId);
        row.setTitle(req.getTitle());
        row.setStatus("draft");
        row.setCategory(req.getCategory());
        row.setCurrentVersion("v1.0");
        row.setShotsJson(emptyShots.toString());
        row.setShotCount(0);
        row.setWordCount(0);
        row.setTotalDuration(0);
        row.setCreatedBy(uid);

        scriptMapper.insert(row);

        ScriptRow fresh = scriptMapper.findById(row.getId());
        return toDetail(fresh);
    }

    @Transactional
    public ScriptDetailDTO createFromTemplate(FromTemplateRequest req) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        Long uid = TenantContext.userId();

        if (!templateRegistry.exists(req.getTemplateKey())) {
            throw ErrorCode.SCRIPT_TEMPLATE_NOT_FOUND.toException();
        }
        ScriptTemplateRegistry.TemplateDef def = templateRegistry.get(req.getTemplateKey());
        ArrayNode shots = templateRegistry.buildShotsJson(req.getTemplateKey());

        Aggregate agg = aggregate(shots);

        ScriptRow row = new ScriptRow();
        row.setScriptId(generateScriptId());
        row.setOrgId(orgId);
        row.setWorkspaceId(wsId);
        row.setTitle(req.getTitle());
        row.setStatus("draft");
        row.setCategory(req.getCategory() != null ? req.getCategory() : def.defaultCategory);
        row.setTemplateKey(req.getTemplateKey());
        row.setCurrentVersion("v1.0");
        row.setShotsJson(shots.toString());
        row.setShotCount(agg.shotCount);
        row.setWordCount(agg.wordCount);
        row.setTotalDuration(agg.totalDuration);
        row.setCreatedBy(uid);

        scriptMapper.insert(row);
        ScriptRow fresh = scriptMapper.findById(row.getId());
        return toDetail(fresh);
    }

    // ---------- update ----------

    @Transactional
    public SaveResponseDTO update(Long id, UpdateScriptRequest req) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        Long uid = TenantContext.userId();

        ScriptRow script = loadScriptOr404(id);
        checkEditPermission(script);

        if (!EDITABLE_STATUS.contains(script.getStatus())) {
            throw ErrorCode.SCRIPT_STATUS_NOT_EDITABLE.toException();
        }

        // rejected/conditional 编辑后自动回到 draft，与 finals 行为一致
        boolean statusReset = !"draft".equals(script.getStatus());

        boolean autoSave = req.getAutoSave() == null || req.getAutoSave();
        String reqVersion = req.getVersion();
        boolean writeSnapshot = !autoSave && reqVersion != null && !reqVersion.isBlank();

        if (writeSnapshot) {
            int dup = versionMapper.countByScriptRefIdAndVersion(script.getId(), reqVersion);
            if (dup > 0) {
                throw ErrorCode.SCRIPT_VERSION_DUPLICATED.toException();
            }
        }

        JsonNode shots = req.getShots() != null ? req.getShots() : objectMapper.createArrayNode();
        Aggregate agg = aggregate(shots);
        String shotsJson = serialize(shots);

        ScriptRow upd = new ScriptRow();
        upd.setId(script.getId());
        upd.setOrgId(orgId);
        upd.setWorkspaceId(wsId);
        upd.setTitle(req.getTitle());
        upd.setShotsJson(shotsJson);
        upd.setCategory(req.getCategory() != null ? req.getCategory() : script.getCategory());
        upd.setCurrentVersion(writeSnapshot ? reqVersion : script.getCurrentVersion());
        upd.setShotCount(agg.shotCount);
        upd.setWordCount(agg.wordCount);
        upd.setTotalDuration(agg.totalDuration);

        int updated = scriptMapper.updateBody(upd);
        if (updated == 0) {
            throw ErrorCode.SCRIPT_NOT_FOUND.toException();
        }

        // V43 · 不再在 PUT 路径同步 shot_previews。
        // DB 的 shot_previews 只由 upload / extract / delete 三个专用端点维护,
        // 前端 TipTap state 里存的是代理 URL,写回 DB 会破坏 canonical MinIO URL。
        // 代价:shot 重排会让旧索引的预览错位,需要用户重新上传 —— 可接受。

        // rejected/conditional 编辑后自动回到 draft
        if (statusReset) {
            scriptMapper.updateStatus(script.getId(), orgId, wsId, "draft", upd.getCurrentVersion());
        }

        if (writeSnapshot) {
            ScriptVersionRow ver = new ScriptVersionRow();
            ver.setScriptRefId(script.getId());
            ver.setVersion(reqVersion);
            ver.setTitle(req.getTitle());
            ver.setShotsJson(shotsJson);
            ver.setShotCount(agg.shotCount);
            ver.setWordCount(agg.wordCount);
            ver.setTotalDuration(agg.totalDuration);
            ver.setSource("manual");
            ver.setCreatedBy(uid);
            versionMapper.insert(ver);
        }

        SaveResponseDTO resp = new SaveResponseDTO();
        resp.setId(script.getId());
        resp.setScriptId(script.getScriptId());
        resp.setVersion(upd.getCurrentVersion());
        resp.setSavedAt(OffsetDateTime.now(ZoneOffset.UTC));
        resp.setWordCount(agg.wordCount);
        resp.setShotCount(agg.shotCount);
        resp.setTotalDuration(agg.totalDuration);
        return resp;
    }

    // ---------- delete ----------

    @Transactional
    public void delete(Long id) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();

        ScriptRow script = loadScriptOr404(id);
        checkEditPermission(script);

        if (!DELETABLE_STATUS.contains(script.getStatus())) {
            throw ErrorCode.SCRIPT_STATUS_NOT_EDITABLE.toException();
        }

        int rows = scriptMapper.softDelete(id, orgId, wsId);
        if (rows == 0) {
            throw ErrorCode.SCRIPT_NOT_FOUND.toException();
        }
    }

    // ---------- versions ----------

    public List<ScriptVersionListItemDTO> listVersions(Long scriptId) {
        requireContext();
        ScriptRow script = loadScriptOr404(scriptId);
        List<ScriptVersionRow> rows = versionMapper.listByScriptRefId(script.getId());
        return rows.stream().map(this::toVersionListItem).toList();
    }

    /** M2-005 · 单条版本详情(含 shots_json 反序列化为 JsonNode)*/
    public ScriptVersionDetailDTO getVersionDetail(Long scriptId, Long versionId) {
        requireContext();
        ScriptRow script = loadScriptOr404(scriptId);
        ScriptVersionRow ver = versionMapper.findByIdAndScriptRefId(versionId, script.getId());
        if (ver == null) {
            throw ErrorCode.SCRIPT_NOT_FOUND.toException();
        }
        ScriptVersionDetailDTO dto = new ScriptVersionDetailDTO();
        dto.setId(ver.getId());
        dto.setVersion(ver.getVersion());
        dto.setSource(ver.getSource());
        dto.setNote(ver.getNote());
        dto.setShotCount(ver.getShotCount());
        dto.setWordCount(ver.getWordCount());
        dto.setTotalDuration(ver.getTotalDuration());
        dto.setCreatedBy(creatorRef(ver.getCreatedBy(), ver.getCreatedByName()));
        dto.setCreatedAt(ver.getCreatedAt());
        dto.setShots(parseShots(ver.getShotsJson()));
        return dto;
    }

    // ---------- submit review (部分实装) ----------

    @Transactional
    public SubmitReviewResponseDTO submitForReview(Long id, SubmitReviewRequest req) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        Long uid = TenantContext.userId();

        ScriptRow script = loadScriptOr404(id);
        checkEditPermission(script);

        if (!EDITABLE_STATUS.contains(script.getStatus())) {
            throw ErrorCode.SCRIPT_STATUS_NOT_EDITABLE.toException();
        }

        String finalVersion = normalizeScriptVersion((req != null && req.getVersion() != null && !req.getVersion().isBlank())
            ? req.getVersion()
            : script.getCurrentVersion());

        // 1. 改状态
        int updated = scriptMapper.updateStatus(
            script.getId(), orgId, wsId, "pending_review", finalVersion);
        if (updated == 0) {
            throw ErrorCode.SCRIPT_NOT_FOUND.toException();
        }

        // 2. 写快照 · source=submit
        String snapshotVersion = nextSubmitSnapshotVersion(script.getId(), finalVersion);

        ScriptVersionRow ver = new ScriptVersionRow();
        ver.setScriptRefId(script.getId());
        ver.setVersion(snapshotVersion);
        ver.setTitle(script.getTitle());
        ver.setShotsJson(script.getShotsJson());
        ver.setShotCount(script.getShotCount());
        ver.setWordCount(script.getWordCount());
        ver.setTotalDuration(script.getTotalDuration());
        ver.setSource("submit");
        ver.setNote(req != null ? req.getNote() : null);
        ver.setCreatedBy(uid);
        versionMapper.insert(ver);

        // 3. M2-007 补全:创建 review 记录,事务同步,失败回滚 script.status + version
        String urgency = (req != null && req.getUrgency() != null && !req.getUrgency().isBlank())
                ? req.getUrgency() : "normal";
        String note = req != null ? req.getNote() : null;
        Long reviewerId = req != null ? req.getReviewerId() : null;
        var reviewRef = reviewService.createReviewForScript(
                script.getId(), script.getScriptId(), finalVersion, reviewerId, urgency, note);

        SubmitReviewResponseDTO resp = new SubmitReviewResponseDTO();
        resp.setId(script.getId());
        resp.setScriptId(script.getScriptId());
        resp.setStatus("pending_review");
        resp.setVersion(finalVersion);
        resp.setSubmittedAt(OffsetDateTime.now(ZoneOffset.UTC));
        resp.setReviewId(reviewRef.reviewId());  // M2-007 返真值
        return resp;
    }

    // ---------- helpers ----------

    private String nextSubmitSnapshotVersion(Long scriptRefId, String finalVersion) {
        String base = normalizeScriptVersion(finalVersion);
        if (isVersionAvailable(scriptRefId, base)) {
            return base;
        }

        String submit = appendVersionSuffix(base, "-submit");
        if (isVersionAvailable(scriptRefId, submit)) {
            return submit;
        }

        for (int i = 2; i <= 999; i++) {
            String candidate = appendVersionSuffix(base, "-s" + i);
            if (isVersionAvailable(scriptRefId, candidate)) {
                return candidate;
            }
        }

        throw ErrorCode.SCRIPT_VERSION_DUPLICATED.toException();
    }

    private boolean isVersionAvailable(Long scriptRefId, String version) {
        return versionMapper.countByScriptRefIdAndVersion(scriptRefId, version) <= 0;
    }

    private static String normalizeScriptVersion(String version) {
        String trimmed = version == null ? "" : version.trim();
        if (trimmed.isEmpty()) {
            trimmed = "v1.0";
        }
        return trimmed.length() <= MAX_VERSION_LENGTH
            ? trimmed
            : trimmed.substring(0, MAX_VERSION_LENGTH);
    }

    private static String appendVersionSuffix(String base, String suffix) {
        String normalizedBase = normalizeScriptVersion(base);
        int keep = Math.max(1, MAX_VERSION_LENGTH - suffix.length());
        if (normalizedBase.length() > keep) {
            normalizedBase = normalizedBase.substring(0, keep);
        }
        return normalizedBase + suffix;
    }

    private void requireContext() {
        if (TenantContext.orgId() == null || TenantContext.workspaceId() == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
    }

    private ScriptRow loadScriptOr404(Long id) {
        ScriptRow row = scriptMapper.findById(id);
        if (row == null) {
            throw ErrorCode.SCRIPT_NOT_FOUND.toException();
        }
        return row;
    }

    /**
     * creator 「仅自己的」守:若当前角色为 creator 且不是脚本创建者 → 403001。
     * super admin / org_admin / ws_admin 不受限(@RequirePermission 已在 controller 层挡权限)。
     * reviewer 无 script:edit 权限，由 @RequirePermission 在 controller 层拦截，不会到达此处。
     */
    private void checkEditPermission(ScriptRow script) {
        if (TenantContext.isSuperAdmin()) return;
        String role = TenantContext.role();
        if ("creator".equals(role)) {
            Long uid = TenantContext.userId();
            if (uid == null || !uid.equals(script.getCreatedBy())) {
                throw ErrorCode.NO_PERMISSION.toException();
            }
        }
    }

    private Aggregate aggregate(JsonNode shots) {
        Aggregate agg = new Aggregate();
        if (shots == null || !shots.isArray()) {
            return agg;
        }
        agg.shotCount = shots.size();
        for (JsonNode shot : shots) {
            int wc = 0;
            wc += textLen(shot, "visual");
            wc += textLen(shot, "voiceover");
            wc += textLen(shot, "notes");
            agg.wordCount += wc;
            JsonNode params = shot.get("params");
            if (params != null && params.isObject()) {
                JsonNode dur = params.get("duration");
                if (dur != null && dur.isNumber()) {
                    agg.totalDuration += dur.asInt();
                }
            }
        }
        return agg;
    }

    private static int textLen(JsonNode shot, String field) {
        JsonNode n = shot.get(field);
        if (n == null || n.isNull()) return 0;
        String s = n.asText("");
        return s == null ? 0 : s.length();
    }

    private String serialize(JsonNode node) {
        try {
            return objectMapper.writeValueAsString(node);
        } catch (JsonProcessingException e) {
            throw ErrorCode.INTERNAL_ERROR.toException();
        }
    }

    private JsonNode parseShots(String shotsJson) {
        if (shotsJson == null || shotsJson.isBlank()) {
            return objectMapper.createArrayNode();
        }
        try {
            return objectMapper.readTree(shotsJson);
        } catch (JsonProcessingException e) {
            log.warn("[script] invalid shots_json in DB, fallback to []: {}", e.getMessage());
            return objectMapper.createArrayNode();
        }
    }

    /** V43 · shot_previews 是 JSON object,格式 {shotIndex(string): previewUrl(string)} */
    private com.fasterxml.jackson.databind.node.ObjectNode parseShotPreviews(String shotPreviewsJson) {
        if (shotPreviewsJson == null || shotPreviewsJson.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode n = objectMapper.readTree(shotPreviewsJson);
            if (n.isObject()) {
                return (com.fasterxml.jackson.databind.node.ObjectNode) n;
            }
            log.warn("[script] shot_previews not object, fallback to {{}}");
            return objectMapper.createObjectNode();
        } catch (JsonProcessingException e) {
            log.warn("[script] invalid shot_previews in DB, fallback to {{}}: {}", e.getMessage());
            return objectMapper.createObjectNode();
        }
    }

    /**
     * V43 · 响应端把 canonical MinIO URL 换成公开代理 URL,
     * 让浏览器/任何站点都能通过 /api/v1/public/... 直接拿到图片字节(无需登录)。
     */
    private com.fasterxml.jackson.databind.node.ObjectNode presignShotPreviews(
            Long scriptId,
            com.fasterxml.jackson.databind.node.ObjectNode canonical) {
        com.fasterxml.jackson.databind.node.ObjectNode out = objectMapper.createObjectNode();
        canonical.fields().forEachRemaining(e -> {
            String v = e.getValue().asText(null);
            if (v == null || v.isBlank()) return;
            out.put(e.getKey(), "/api/v1/public/scripts/" + scriptId
                    + "/shots/" + e.getKey() + "/preview-frame");
        });
        return out;
    }

    private String generateScriptId() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        String ym = String.format("%04d-%02d", now.getYear(), now.getMonthValue());
        StringBuilder sb = new StringBuilder(5);
        for (int i = 0; i < 5; i++) {
            sb.append(HEX[RAND.nextInt(16)]);
        }
        return "SCR-" + ym + "-" + sb;
    }

    private static String trimOrNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private ScriptListItemDTO toListItem(ScriptRow row) {
        ScriptListItemDTO dto = new ScriptListItemDTO();
        dto.setId(row.getId());
        dto.setScriptId(row.getScriptId());
        dto.setTitle(row.getTitle());
        dto.setStatus(row.getStatus());
        dto.setCategory(row.getCategory());
        dto.setCurrentVersion(row.getCurrentVersion());
        dto.setShotCount(row.getShotCount());
        dto.setWordCount(row.getWordCount());
        dto.setTotalDuration(row.getTotalDuration());
        dto.setCreatedBy(creatorRef(row.getCreatedBy(), row.getCreatedByName()));
        dto.setCreatedAt(row.getCreatedAt());
        dto.setUpdatedAt(row.getUpdatedAt());
        return dto;
    }

    private ScriptDetailDTO toDetail(ScriptRow row) {
        ScriptDetailDTO dto = new ScriptDetailDTO();
        dto.setId(row.getId());
        dto.setScriptId(row.getScriptId());
        dto.setTitle(row.getTitle());
        dto.setStatus(row.getStatus());
        dto.setCategory(row.getCategory());
        dto.setTemplateKey(row.getTemplateKey());
        dto.setCurrentVersion(row.getCurrentVersion());
        dto.setShots(parseShots(row.getShotsJson()));
        dto.setShotPreviews(presignShotPreviews(row.getId(), parseShotPreviews(row.getShotPreviews())));
        dto.setShotCount(row.getShotCount());
        dto.setWordCount(row.getWordCount());
        dto.setTotalDuration(row.getTotalDuration());
        dto.setCreatedBy(creatorRef(row.getCreatedBy(), row.getCreatedByName()));
        dto.setCreatedAt(row.getCreatedAt());
        dto.setUpdatedAt(row.getUpdatedAt());
        return dto;
    }

    private ScriptVersionListItemDTO toVersionListItem(ScriptVersionRow row) {
        ScriptVersionListItemDTO dto = new ScriptVersionListItemDTO();
        dto.setId(row.getId());
        dto.setVersion(row.getVersion());
        dto.setSource(row.getSource());
        dto.setNote(row.getNote());
        dto.setShotCount(row.getShotCount());
        dto.setWordCount(row.getWordCount());
        dto.setTotalDuration(row.getTotalDuration());
        dto.setCreatedBy(creatorRef(row.getCreatedBy(), row.getCreatedByName()));
        dto.setCreatedAt(row.getCreatedAt());
        return dto;
    }

    private ScriptListItemDTO.CreatorRef creatorRef(Long id, String name) {
        ScriptListItemDTO.CreatorRef ref = new ScriptListItemDTO.CreatorRef();
        ref.setId(id);
        ref.setName(name);
        return ref;
    }

    private static class Aggregate {
        int shotCount = 0;
        int wordCount = 0;
        int totalDuration = 0;
    }

    // ─── 纯描述模式 ──────────────────────────────────────────────────────────

    @Transactional
    private ScriptDetailDTO generateFromDescription(ScriptDraftGenerateRequest req) {
        String prompt = req.getPrompt();
        if (prompt == null || prompt.isBlank()) {
            throw ErrorCode.INVALID_PARAM.toException();
        }

        int descTotalSec = req.getTargetDuration() != null && req.getTargetDuration() > 0 ? req.getTargetDuration() : 60;
        int descShotCount = ScriptGeneratePrompt.computeShotCount(descTotalSec);
        String systemPrompt = ScriptGeneratePrompt.buildSystem(descShotCount);
        String userPrompt = buildDescriptionUserPrompt(prompt, req.getTargetDuration(), req.getStyle());
        log.info("[script.generateFromDescription] request targetDuration={} requestedShotCount={} sysPromptLen={} userPromptLen={}",
                descTotalSec, descShotCount, systemPrompt.length(), userPrompt.length());

        AiInfraProperties.Yunwu yunwu = aiInfraProperties.getYunwu();
        if (yunwu == null || yunwu.getApiKey() == null || yunwu.getApiKey().isBlank()) {
            throw ErrorCode.DASHSCOPE_KEY_MISSING.toException();
        }

        String textModel = systemConfigService.getTextDefaultModel();
        OpenAiCompatibleTextClient.TextResult textResult =
                textClient.complete(yunwu.getBaseUrl(), yunwu.getApiKey(), textModel,
                        systemPrompt, userPrompt);

        ArrayNode shots = parseShotsFromModelOutput(textResult.content);
        if (shots.isEmpty()) {
            log.warn("[script.generateFromDescription] parsed 0 shots. promptLen={} rawLen={}",
                    prompt.length(), textResult.content == null ? 0 : textResult.content.length());
            throw ErrorCode.SCRIPT_AI_GEN_PARSE_FAILED.toException();
        }
        int descMinAcceptable = Math.max(1, descShotCount / 2);
        if (shots.size() < descMinAcceptable) {
            log.warn("[script.generateFromDescription] reject: requested={} parsed={} minAcceptable={} —— 模型未按要求输出足够分镜,让用户重试",
                    descShotCount, shots.size(), descMinAcceptable);
            throw ErrorCode.SCRIPT_AI_GEN_PARSE_FAILED.toException();
        }
        if (shots.size() < descShotCount) {
            log.warn("[script.generateFromDescription] ⚠ shotCount mismatch (tolerated): requested={} parsed={}",
                    descShotCount, shots.size());
        }

        if (Boolean.TRUE.equals(req.getDryRun())) {
            ScriptDetailDTO dryDto = new ScriptDetailDTO();
            dryDto.setTitle("AI 脚本草稿(未落库)");
            dryDto.setStatus("draft");
            dryDto.setShots(shots);
            dryDto.setShotCount(shots.size());
            Aggregate agg = aggregate(shots);
            dryDto.setWordCount(agg.wordCount);
            dryDto.setTotalDuration(agg.totalDuration);
            return dryDto;
        }

        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        Long uid = TenantContext.userId();
        Aggregate agg = aggregate(shots);

        ScriptRow row = new ScriptRow();
        row.setScriptId(generateScriptId());
        row.setOrgId(orgId);
        row.setWorkspaceId(wsId);
        row.setTitle(req.getScriptName() != null && !req.getScriptName().isBlank()
                ? req.getScriptName()
                : "AI 脚本草稿");
        row.setStatus("draft");
        row.setCategory(req.getStyle());
        row.setTemplateKey(req.getTemplateKey());
        row.setCurrentVersion("v1.0");
        row.setShotsJson(shots.toString());
        row.setShotCount(agg.shotCount);
        row.setWordCount(agg.wordCount);
        row.setTotalDuration(agg.totalDuration);
        row.setCreatedBy(uid);

        scriptMapper.insert(row);
        ScriptRow fresh = scriptMapper.findById(row.getId());

        log.info("[script.generateFromDescription] ok scriptId={} shots={} tokens={} latencyMs={}",
                fresh.getScriptId(), agg.shotCount, textResult.totalTokens, textResult.latencyMs);
        return toDetail(fresh);
    }

    private String buildDescriptionUserPrompt(String description, Integer targetDuration, String style) {
        int secondsPerShot = 8;
        int totalSeconds = targetDuration != null && targetDuration > 0 ? targetDuration : 60;
        int shotCount = Math.max(1, totalSeconds / secondsPerShot);

        StringBuilder sb = new StringBuilder();
        sb.append("请根据以下描述生成一份短视频分镜脚本。\n\n");
        sb.append("【创作描述】\n").append(description).append("\n\n");
        if (style != null && !style.isBlank()) {
            sb.append("【风格要求】").append(style).append("\n\n");
        }
        sb.append("【要求】\n");
        sb.append("- 生成 ").append(shotCount).append(" 个分镜，每镜约 ").append(secondsPerShot).append(" 秒\n");
        sb.append("- 每个分镜的 JSON 结构如下（所有字段必须存在）：\n");
        sb.append("  { index, title, timeRange, visual, voiceover, notes,\n");
        sb.append("    params: { duration(int秒数), scene(只能是 wide/medium/closeup/extreme_closeup 之一),\n");
        sb.append("              camera(只能是 static/pan/zoom_in/zoom_out/dolly/handheld 之一),\n");
        sb.append("              sfx, props }, assetRefs: [] }\n");
        sb.append("- 整体结构：{\"shots\": [...]}\n");
        return sb.toString();
    }
}
