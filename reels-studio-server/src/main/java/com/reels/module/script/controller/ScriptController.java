package com.reels.module.script.controller;

import com.reels.common.PageResult;
import com.reels.common.Result;
import com.reels.common.tenant.RequirePermission;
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
import com.reels.module.ai.entity.AiParseTask;
import com.reels.module.ai.queue.AiTaskEnqueueService;
import com.reels.module.script.dto.ScriptGenEnqueueRequest;
import com.reels.module.script.service.ScriptContextPacker;
import com.reels.module.script.service.ScriptService;
import com.reels.module.script.service.ScriptShotPreviewService;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * M2-002 脚本 CRUD controller · 8 端点。
 *
 * 权限(V2 seed 预置 · 零迁移):
 *   - GET    列表 / 详情 / versions          · script:view
 *   - POST   /scripts + /scripts/from-template · script:create
 *   - PUT    /scripts/{id}                    · script:edit(creator 仅自己的 · service 层守)
 *   - DELETE /scripts/{id}                    · script:edit(同上)
 *   - POST   /scripts/{id}/submit-review      · review:submit
 */
@RestController
@RequestMapping("/api/v1/scripts")
@RequiredArgsConstructor
public class ScriptController {

    private final ScriptService scriptService;
    private final AiTaskEnqueueService aiTaskEnqueueService;
    private final ScriptShotPreviewService shotPreviewService;

    @GetMapping
    @RequirePermission("script:view")
    public Result<PageResult<ScriptListItemDTO>> list(@Valid @ModelAttribute ScriptListQuery query) {
        return Result.ok(scriptService.list(query));
    }

    @PostMapping
    @RequirePermission("script:create")
    public Result<ScriptDetailDTO> create(@Valid @RequestBody CreateScriptRequest req) {
        return Result.ok(scriptService.createEmpty(req));
    }

    @PostMapping("/from-template")
    @RequirePermission("script:create")
    public Result<ScriptDetailDTO> createFromTemplate(@Valid @RequestBody FromTemplateRequest req) {
        return Result.ok(scriptService.createFromTemplate(req));
    }

    @GetMapping("/{id}")
    @RequirePermission("script:view")
    public Result<ScriptDetailDTO> getDetail(@PathVariable Long id) {
        return Result.ok(scriptService.getDetail(id));
    }

    @PutMapping("/{id}")
    @RequirePermission("script:edit")
    public Result<SaveResponseDTO> update(@PathVariable Long id,
                                          @Valid @RequestBody UpdateScriptRequest req) {
        return Result.ok(scriptService.update(id, req));
    }

    @DeleteMapping("/{id}")
    @RequirePermission("script:edit")
    public Result<Void> delete(@PathVariable Long id) {
        scriptService.delete(id);
        return Result.ok();
    }

    @GetMapping("/{id}/versions")
    @RequirePermission("script:view")
    public Result<List<ScriptVersionListItemDTO>> listVersions(@PathVariable Long id) {
        return Result.ok(scriptService.listVersions(id));
    }

    /** M2-005 · 单条版本详情(含 shots_json)*/
    @GetMapping("/{id}/versions/{versionId}")
    @RequirePermission("script:view")
    public Result<ScriptVersionDetailDTO> getVersionDetail(
            @PathVariable Long id,
            @PathVariable Long versionId) {
        return Result.ok(scriptService.getVersionDetail(id, versionId));
    }

    /**
     * M3 · 从 AI 解析结果生成脚本草稿。
     *
     * <p>Service 要求 {@code sourceType == single_asset} 且只传一条 assetId;
     * 素材必须至少有一项:口播稿(P1)/视觉解析(P2)/拉片爆点。
     * 三者全空 → 422001;多素材 → 501002(M4 支持)。</p>
     */
    @PostMapping("/from-ai-parse")
    @RequirePermission("script:create")
    public Result<ScriptDetailDTO> generateFromAiParse(@Valid @RequestBody ScriptDraftGenerateRequest req) {
        return Result.ok(scriptService.generateFromAiParse(req));
    }

    /**
     * M3 · 脚本生成预检 —— 查某条素材是否有可用上下文(SRT / 视觉 / 爆点)。
     * 前端 AiGenerateScriptDialog 打开时调一次,返回 3 个布尔用来显示 chips
     * 和决定是否禁用生成按钮。
     */
    @GetMapping("/from-ai-parse/preflight/{assetId}")
    @RequirePermission("script:create")
    public Result<ScriptContextPacker.Preflight> scriptGenPreflight(@PathVariable Long assetId) {
        return Result.ok(scriptService.preflight(assetId));
    }

    /**
     * M3 异步化 · 将 AI 脚本生成任务投入队列，立即返回。
     * <p>前端收到响应后即可关闭弹窗；Worker 消费完成后推站内通知。</p>
     *
     * <p>错误码：
     * <ul>
     *   <li>404001 素材不存在（preflight 内部抛出）</li>
     *   <li>422001 素材无可用 AI 上下文</li>
     * </ul>
     */
    @PostMapping("/from-ai-parse/enqueue")
    @RequirePermission("script:create")
    public Result<Map<String, Object>> enqueueScriptGen(
            @Valid @RequestBody ScriptGenEnqueueRequest req) {
        // preflight 校验仅在有素材时执行（纯描述模式跳过）
        if (req.getAssetId() != null) {
            ScriptContextPacker.Preflight pf = scriptService.preflight(req.getAssetId());
            if (!pf.hasSrt && !pf.hasVision && !pf.hasHotspots) {
                throw com.reels.common.ErrorCode.SCRIPT_AI_GEN_NO_CONTEXT.toException();
            }
        }
        AiParseTask task = aiTaskEnqueueService.enqueueScriptGen(
                req.getAssetId(),
                req.getScriptName(),
                req.getStyle(),
                req.getTargetDuration(),
                req.getPrompt()
        );
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("taskId", task.getTaskId());
        resp.put("id", task.getId());
        return Result.ok(resp);
    }

    @PostMapping("/{id}/submit-review")
    @RequirePermission("review:submit")
    public Result<SubmitReviewResponseDTO> submitForReview(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) SubmitReviewRequest req) {
        return Result.ok(scriptService.submitForReview(id, req));
    }

    // ─── V43 · 分镜预览帧 ────────────────────────────────────────────────────

    /**
     * V43 · 上传分镜预览帧(JPG / PNG / WebP,≤5MB)。
     * 返回更新后的 shotPreviews 完整映射(前端直接覆盖本地 state)。
     */
    @PostMapping("/{id}/shots/{shotIndex}/preview-frame")
    @RequirePermission("script:edit")
    public Result<ObjectNode> uploadShotPreview(
            @PathVariable Long id,
            @PathVariable int shotIndex,
            @RequestParam("file") MultipartFile file) {
        return Result.ok(shotPreviewService.upload(id, shotIndex, file));
    }

    /**
     * V43 · 从该分镜关联的第一个素材在 range 起点自动抽帧;没有关联素材
     * 抛 SHOT_PREVIEW_ASSET_MISSING,前端提示用户手动上传。
     */
    @PostMapping("/{id}/shots/{shotIndex}/preview-frame/extract")
    @RequirePermission("script:edit")
    public Result<ObjectNode> extractShotPreview(
            @PathVariable Long id,
            @PathVariable int shotIndex) {
        return Result.ok(shotPreviewService.extract(id, shotIndex));
    }

    /** V43 · 清除分镜预览帧(存储里的孤儿对象暂不同步删)。 */
    @DeleteMapping("/{id}/shots/{shotIndex}/preview-frame")
    @RequirePermission("script:edit")
    public Result<ObjectNode> deleteShotPreview(
            @PathVariable Long id,
            @PathVariable int shotIndex) {
        return Result.ok(shotPreviewService.delete(id, shotIndex));
    }
}
