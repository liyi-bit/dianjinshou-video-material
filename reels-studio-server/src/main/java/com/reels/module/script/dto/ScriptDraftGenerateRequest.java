package com.reels.module.script.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * AI 解析结果 → 脚本草稿 生成请求
 *
 * 字段语义：
 *   - sourceType:     单素材 / 多素材合成 / 整文件夹 / 纯描述
 *   - assetIds:       源素材 ID 列表（single_asset 时必填，free_description 时为 null）
 *   - scriptName:     脚本标题，为空时由 Service 生成默认值
 *   - templateKey:    可选模板骨架
 *   - targetDuration: 目标总时长（秒），用于反推每镜时长
 *   - style:          生成风格 hint
 *   - prompt:         用户补充的自由指令；free_description 时为主要输入
 *   - dryRun:         true 仅返回草稿不落库
 */
@Data
public class ScriptDraftGenerateRequest {

    @NotNull
    private SourceType sourceType;

    @NotEmpty
    @Size(max = 50)
    private List<String> assetIds;   // free_description 时由 handler 程序构造，不走 @Valid

    @Size(max = 100)
    private String scriptName;       // 新增：脚本标题，为空时由 Service 生成默认值

    @Size(max = 50)
    private String templateKey;

    private Integer targetDuration;

    @Size(max = 20)
    private String style;

    @Size(max = 2000)
    private String prompt;

    private Boolean dryRun;

    public enum SourceType {
        single_asset,
        multi_asset,
        folder,
        free_description   // 纯描述模式，不依赖素材 AI 上下文
    }
}
