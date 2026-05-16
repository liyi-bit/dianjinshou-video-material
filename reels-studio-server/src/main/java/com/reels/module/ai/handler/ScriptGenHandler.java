package com.reels.module.ai.handler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reels.common.tenant.TenantContext;
import com.reels.module.ai.entity.AiParseTask;
import com.reels.module.ai.mapper.AiParseTaskMapper;
import com.reels.module.notification.service.NotificationProducer;
import com.reels.module.script.dto.ScriptDetailDTO;
import com.reels.module.script.dto.ScriptDraftGenerateRequest;
import com.reels.module.script.service.ScriptService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * SCRIPT_GEN level 任务处理器。
 * <p>由 {@link com.reels.module.ai.queue.AiTaskWorker} 在消费到 level=SCRIPT_GEN 时调用。</p>
 * <p>流程：解析 task.resultSummary 中的生成参数 → 调 ScriptService.generateFromAiParse →
 * 写回 task.script_id → 推站内通知。</p>
 * <p>markRunning / markCompleted / markFailed 状态机由 AiTaskWorker 负责；
 * 本方法只做核心业务，抛出的异常由 Worker 捕获后 markFailed。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScriptGenHandler {

    private final ScriptService scriptService;
    private final AiParseTaskMapper taskMapper;
    private final NotificationProducer notificationProducer;
    private final ObjectMapper objectMapper;

    /**
     * 执行脚本生成任务。支持有素材模式（assetId 不为 null）和纯描述模式（assetId 为 null）。
     */
    public void handle(AiParseTask task) {
        ScriptGenParams params = parseParams(task.getResultSummary());

        ScriptDraftGenerateRequest req = new ScriptDraftGenerateRequest();
        if (task.getAssetId() != null) {
            req.setSourceType(ScriptDraftGenerateRequest.SourceType.single_asset);
            req.setAssetIds(List.of(String.valueOf(task.getAssetId())));
        } else {
            req.setSourceType(ScriptDraftGenerateRequest.SourceType.free_description);
        }
        if (params.scriptName != null && !params.scriptName.isBlank()) req.setScriptName(params.scriptName);
        if (params.style != null && !params.style.isBlank()) req.setStyle(params.style);
        if (params.targetDuration != null) req.setTargetDuration(params.targetDuration);
        if (params.prompt != null && !params.prompt.isBlank()) req.setPrompt(params.prompt);

        // 更新进度：开始调模型
        taskMapper.updateProgress(task.getTaskId(), 10, "正在调用 AI 模型…");

        ScriptDetailDTO result = scriptService.generateFromAiParse(req);

        // 写回 script_id
        taskMapper.updateScriptId(task.getId(), result.getId());
        taskMapper.updateProgress(task.getTaskId(), 100, "脚本生成完成");

        // 推通知（type=system，用户可在通知面板点击「查看脚本」跳转）
        String title = "脚本草稿已生成 · " + result.getTitle();
        String body = task.getAssetId() != null
                ? "AI 已根据素材 #" + task.getAssetId() + " 完成脚本生成，共 " + result.getShotCount() + " 个镜头"
                : "AI 已根据描述完成脚本生成，共 " + result.getShotCount() + " 个镜头";
        notificationProducer.send(
                TenantContext.orgId(),
                TenantContext.workspaceId(),
                TenantContext.userId(),
                "system",
                title,
                body,
                "/scripts",
                "/scripts",
                null
        );

        log.info("[script-gen-handler] done taskId={} scriptId={} shots={} assetId={}",
                task.getTaskId(), result.getId(), result.getShotCount(), task.getAssetId());
    }

    private ScriptGenParams parseParams(String json) {
        ScriptGenParams p = new ScriptGenParams();
        if (json == null || json.isBlank()) return p;
        try {
            JsonNode node = objectMapper.readTree(json);
            if (node.has("scriptName")) p.scriptName = node.get("scriptName").asText();
            if (node.has("style") && !node.get("style").isNull()) p.style = node.get("style").asText(null);
            if (node.has("targetDuration") && !node.get("targetDuration").isNull())
                p.targetDuration = node.get("targetDuration").asInt();
            if (node.has("prompt") && !node.get("prompt").isNull()) p.prompt = node.get("prompt").asText(null);
        } catch (Exception e) {
            log.warn("[script-gen-handler] failed to parse params json: {}", e.getMessage());
        }
        return p;
    }

    private static class ScriptGenParams {
        String scriptName;
        String style;
        Integer targetDuration;
        String prompt;
    }
}
