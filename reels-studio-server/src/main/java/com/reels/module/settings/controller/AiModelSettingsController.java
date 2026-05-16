package com.reels.module.settings.controller;

import com.reels.common.Result;
import com.reels.common.tenant.RequireSuperAdmin;
import com.reels.module.ai.vision.VisionTestResult;
import com.reels.module.settings.dto.AiModelSettingsDTO;
import com.reels.module.settings.dto.SpeechTestRequest;
import com.reels.module.settings.dto.SpeechTestResult;
import com.reels.module.settings.dto.UpdateAiModelSettingsRequest;
import com.reels.module.settings.dto.VisionTestRequest;
import com.reels.module.settings.dto.YunwuConnectivityTestRequest;
import com.reels.module.settings.service.AiModelSettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 系统设置 · AI 模型配置页。
 *
 * <p>GET：所有已登录用户可查看（用于超管锁定层：非超管看到但不能编辑）。
 * PUT / 测试接口：仅系统超级管理员（@RequireSuperAdmin）。</p>
 */
@RestController
@RequestMapping("/api/v1/settings/ai-model")
@RequiredArgsConstructor
public class AiModelSettingsController {

    private final AiModelSettingsService service;

    /** 查看 AI 模型配置（所有已登录用户，含非超管查看模式）。 */
    @GetMapping
    public Result<AiModelSettingsDTO> get() {
        return Result.ok(service.getCurrent());
    }

    /** 保存 AI 模型配置（仅系统超管）。 */
    @PutMapping
    @RequireSuperAdmin
    public Result<AiModelSettingsDTO> update(@Valid @RequestBody UpdateAiModelSettingsRequest req) {
        return Result.ok(service.update(req));
    }

    /** 测试腾讯云 ASR 连通性（仅系统超管）。 */
    @PostMapping("/speech/test")
    @RequireSuperAdmin
    public Result<SpeechTestResult> testSpeech(@Valid @RequestBody SpeechTestRequest req) {
        return Result.ok(service.testSpeechCredentials(req));
    }

    /**
     * 测试云雾视觉模型连通性（仅系统超管）。
     * 支持带入页面未保存的云雾 Key / 开关,实现"改什么测什么"的实时联动。
     */
    @PostMapping("/vision/test")
    @RequireSuperAdmin
    public Result<VisionTestResult> testVision(@Valid @RequestBody VisionTestRequest req) {
        return Result.ok(service.testVisionModel(
                req.getModel(),
                req.getYunwuApiKey(),
                req.getYunwuManualKeyEnabled()));
    }

    /**
     * 测试脚本生成模型（文字模型）连通性（仅系统超管）。
     * 支持带入页面未保存的云雾 Key / 开关,实现"改什么测什么"的实时联动。
     */
    @PostMapping("/text/test")
    @RequireSuperAdmin
    public Result<VisionTestResult> testText(@Valid @RequestBody VisionTestRequest req) {
        return Result.ok(service.testTextModel(
                req.getModel(),
                req.getYunwuApiKey(),
                req.getYunwuManualKeyEnabled()));
    }

    /**
     * 测试云雾 API Key 连通性(仅鉴权 + 网关可达性,不测具体模型)。
     * 支持带入页面未保存的 Key / 开关。请求体可为空 {} 表示按 DB 保存值测试。
     * 仅超管可调用。
     */
    @PostMapping("/yunwu/test")
    @RequireSuperAdmin
    public Result<VisionTestResult> testYunwu(@RequestBody(required = false) YunwuConnectivityTestRequest req) {
        String key = req == null ? null : req.getYunwuApiKey();
        Boolean enabled = req == null ? null : req.getYunwuManualKeyEnabled();
        return Result.ok(service.testYunwuConnectivity(key, enabled));
    }
}
