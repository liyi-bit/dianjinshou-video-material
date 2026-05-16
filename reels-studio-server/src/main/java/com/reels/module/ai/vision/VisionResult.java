package com.reels.module.ai.vision;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Collections;
import java.util.List;

/**
 * 视觉分析结构化结果 · M1-023 调整 6 铺路。
 *
 * <p>字段对齐 plan §TASK-M1-023 规范,覆盖 M3 计划书「调整 6 · 视觉引擎可配置」
 * 里提到的全部语义维度(场景 / 情绪 / 钩子强度 / 物体 / 是否有人 / 视频类型 / 运镜 / 色调)。
 * 未来 M3 {@code OpenAICompatibleVisionEngine} 通过 5 类型 Prompt 模板填这些字段。</p>
 *
 * <p>M1 阶段只有 {@code tags + summary + costMeta} 会被 {@code ai_analysis_result} 真正存储,
 * 其他字段供 M3 引擎按需填写,Pipeline 暂不读(前向兼容)。</p>
 */
@Data
@NoArgsConstructor
public class VisionResult {

    /** 1 句话标题 / 主题。 */
    private String title;
    /** 1~2 句话摘要。 */
    private String summary;
    /** 5~10 个关键词标签。 */
    private List<String> tags = Collections.emptyList();

    /** 场景(室内/室外/办公/户外/…)。 */
    private String scene;
    /** 情绪(欢快/紧张/温馨/…)。 */
    private String mood;
    /** 开场钩子强度(weak/medium/strong)。 */
    private String hookStrength;
    /** 出现的物体清单。 */
    private List<String> objects = Collections.emptyList();
    /** 是否出现人物。 */
    private boolean hasPerson;
    /** 视频类型(vlog/教学/带货/…)。 */
    private String videoType;
    /** 运镜(固定机位/推拉/跟拍/…)。 */
    private String camerawork;
    /** 色调(冷/暖/中性/…)。 */
    private String colorTone;

    /** 模型原始 JSON 返回(审计 / 重解析)。 */
    private String rawResponse;
    /** AI 输出的结构化内容 JSON(从 choices[0].message.content 提取,去掉 markdown fence)。 */
    private String contentJson;
    /** 成本审计 JSON 字符串({tokens, latency_ms, api_cost_cny, model})。 */
    private String costMeta;
}
