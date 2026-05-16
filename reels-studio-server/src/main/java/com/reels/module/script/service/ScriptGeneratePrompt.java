package com.reels.module.script.service;

import com.reels.module.breakdown.entity.BreakdownHotspot;

import java.util.List;

/**
 * M3 · AI 脚本生成 prompt 模板。
 *
 * <p>风格参照 {@link com.reels.module.breakdown.service.HotspotPrompt}:
 * 结构化 JSON 输出 + 字段要求 + 输出约束(不要围栏、不要解释)。</p>
 *
 * <p>user prompt 按分层优先级塞入上下文,触及字符预算硬截断:
 * 口播稿 3k → 爆点 2k → 视觉摘要 1k。中文 1.5 char ≈ 1 token 的粗略估计。</p>
 */
public final class ScriptGeneratePrompt {

    private ScriptGeneratePrompt() {}

    // 字符预算(不是 token,中文 1.5 char/token 粗估)
    private static final int SRT_BUDGET_CHARS = 4500;      // ~3000 token
    private static final int HOTSPOT_BUDGET_CHARS = 3000;  // ~2000 token
    private static final int VISION_BUDGET_CHARS = 1500;   // ~1000 token

    /**
     * 构建 system prompt。shotCount 由调用方从 targetDuration 反算传入。
     *
     * <p><b>2026-04-17 重写</b>:改为**扁平 schema** —— duration/scene/camera 等字段直接
     * 放 shot 顶层,不再嵌套 params 对象。原因:qwen-max 在 OpenAI 兼容协议下对深层嵌套
     * 对象的结构化输出不稳定,会把 params 的 key 平铺到 shot 顶层并截断 key 名
     * (观察到 {@code "params":"durati","scen":"camer"} 等错位)。扁平 schema +
     * 真实 2-shot 示例让模型一次看懂结构,服务端 {@code ensureParams} 再拼回嵌套形态。</p>
     */
    public static String buildSystem(int shotCount) {
        return """
                你是一位资深短视频编剧,你的任务是根据用户给出的素材解析数据,输出一份可直接拍摄的分镜脚本 JSON。

                === 输出格式(严格遵守)===
                只返回 JSON,不要 ``` 围栏,不要任何解释文字。
                顶层结构:{"shots": [...]},shots 数组恰好 %d 个元素,不多不少。

                每个 shot 对象使用**扁平字段**(禁止嵌套 params 对象),字段清单:
                  index      — 整数,从 1 递增
                  title      — 中文小标题,≤12 字,非空
                  timeRange  — 字符串,格式 "MM:SS-MM:SS",各 shot 连续且覆盖目标总时长
                  visual     — 画面描述,40-80 字,非空
                  voiceover  — 口播文案,30-60 字,非空
                  notes      — 拍摄提示,可空字符串
                  duration   — 整数秒数,>0
                  scene      — 只能是这 4 个英文值之一:wide, medium, closeup, extreme_closeup
                  camera     — 只能是这 6 个英文值之一:static, pan, zoom_in, zoom_out, dolly, handheld
                  sfx        — 音效关键词,可空
                  props      — 道具关键词,可空

                === 示例(展示结构和风格,不要照抄内容)===
                {"shots":[
                  {"index":1,"title":"开场钩子","timeRange":"00:00-00:06","visual":"广角镜头切入产品展示台,聚光灯从顶部缓慢推下,主角入镜","voiceover":"不少人来大连都踩过这个坑,今天我把 6 个雷点一次讲清楚","notes":"保持节奏紧凑","duration":6,"scene":"wide","camera":"dolly","sfx":"","props":""},
                  {"index":2,"title":"雷点一","timeRange":"00:06-00:14","visual":"特写镜头推向餐桌,食物冒着热气,配图文指出价格陷阱","voiceover":"第一个坑就是跟团走大众网红店,人均 200+ 吃到的多是预制菜","notes":"","duration":8,"scene":"closeup","camera":"zoom_in","sfx":"滋滋声","props":"价格牌"}
                ]}

                === 创作原则 ===
                1. 口播稿优先:如果用户提供原片口播稿,按时间线切成 %d 段,每段作为一条 shot 的 voiceover,保留原意可精简。
                2. 爆点提炼:如果有爆点标注,把关键爆点分散到不同镜头,让节奏跟爆点走。
                3. 视觉兜底:只有视觉摘要时,基于画面逆向推断脚本。
                4. 所有 shot 的 duration 总和 ≈ 目标时长(±10%%)。
                5. scene 和 camera 要随内容变化,不要每个镜头都用同一个值。
                6. visual 和 voiceover 禁止空串。

                === 最后一次强调 ===
                shots 数组严格 %d 个。只返回纯 JSON。使用扁平字段,不要嵌套 params。
                """.formatted(shotCount, shotCount, shotCount);
    }

    /** 构建 user prompt。分层塞入上下文,控制字符预算。 */
    public static String buildUser(ScriptContextPacker.ScriptContext ctx,
                                   Integer targetDurationSec,
                                   String styleHint,
                                   String userPrompt) {
        int totalSeconds = targetDurationSec != null && targetDurationSec > 0 ? targetDurationSec : 60;
        int shotCount = computeShotCount(totalSeconds);
        int secondsPerShot = totalSeconds / shotCount;

        StringBuilder sb = new StringBuilder(8000);
        sb.append("请根据下列素材的已有解析数据生成一份分镜脚本。\n\n");

        sb.append("**目标参数**:\n");
        sb.append("- 目标时长: ").append(totalSeconds).append(" 秒\n");
        sb.append("- 镜头数量: **").append(shotCount).append(" 个分镜**（严格，不能多也不能少），每镜约 ").append(secondsPerShot).append(" 秒\n");
        sb.append("- 风格: ").append(styleHint == null || styleHint.isBlank() ? "自由" : styleHint).append("\n");
        if (userPrompt != null && !userPrompt.isBlank()) {
            sb.append("- 用户补充指令: ").append(truncate(userPrompt, 500)).append("\n");
        }
        sb.append("\n");
        sb.append("**需要填充的时间分段**（每段对应一个 shot，共 ").append(shotCount).append(" 段）：\n");
        for (int i = 0; i < shotCount; i++) {
            int start = i * secondsPerShot;
            int end = (i == shotCount - 1) ? totalSeconds : (i + 1) * secondsPerShot;
            sb.append("  ").append(i + 1).append(". timeRange=\"")
              .append(formatSec(start)).append("-").append(formatSec(end))
              .append("\"（第 ").append(i + 1).append(" 镜，visual/voiceover 均不可为空）\n");
        }
        sb.append("\n");

        // 第一层 · 口播稿(最高优先级)
        if (ctx.hasSrt()) {
            sb.append("=== 素材口播稿(P1 Whisper 转写) ===\n");
            sb.append(truncate(ctx.srt, SRT_BUDGET_CHARS));
            sb.append("\n\n");
        }

        // 第二层 · 爆点标注
        if (ctx.hasHotspots()) {
            sb.append("=== 爆点标注(拉片分析) ===\n");
            appendHotspots(sb, ctx.hotspots, HOTSPOT_BUDGET_CHARS);
            sb.append("\n");
        }

        // 第三层 · 视觉摘要
        if (ctx.hasVision()) {
            sb.append("=== AI 视觉解析(P2 Qwen-VL) ===\n");
            int remaining = VISION_BUDGET_CHARS;
            if (ctx.visionSummary != null && !ctx.visionSummary.isBlank()) {
                String s = truncate(ctx.visionSummary, Math.min(remaining, 600));
                sb.append("摘要: ").append(s).append("\n");
                remaining -= s.length();
            }
            if (ctx.visionTags != null && ctx.visionTags.length > 0 && remaining > 0) {
                String tagLine = "标签: " + String.join(", ", ctx.visionTags);
                sb.append(truncate(tagLine, remaining)).append("\n");
                remaining -= Math.min(tagLine.length(), remaining);
            }
            // 前两层都空时才塞 visionRaw,作为最后的兜底上下文
            if (!ctx.hasSrt() && !ctx.hasHotspots()
                    && ctx.visionRaw != null && !ctx.visionRaw.isBlank() && remaining > 200) {
                sb.append("原始解析: ").append(truncate(ctx.visionRaw, remaining)).append("\n");
            }
            sb.append("\n");
        }

        sb.append("---\n现在请输出 JSON 分镜脚本。");
        return sb.toString();
    }

    private static void appendHotspots(StringBuilder sb, List<BreakdownHotspot> hotspots, int budget) {
        int written = 0;
        for (int i = 0; i < hotspots.size(); i++) {
            BreakdownHotspot h = hotspots.get(i);
            String line = String.format(
                    "[%02d] %s - %s | %s / %s%s%s%s%s\n",
                    i + 1,
                    formatMs(h.getStartMs()),
                    formatMs(h.getEndMs()),
                    nullToDash(h.getTitle()),
                    nullToDash(h.getCategory()),
                    nonEmpty(" | 关键元素: ", h.getKeyElements()),
                    nonEmpty(" | 内容策略: ", h.getContentStrategy()),
                    nonEmpty(" | 制作技巧: ", h.getProductionSkill()),
                    h.getTags() != null && h.getTags().length > 0
                            ? " | 标签: " + String.join(",", h.getTags())
                            : ""
            );
            if (written + line.length() > budget) {
                sb.append("...(爆点超出上下文预算,已截断)\n");
                return;
            }
            sb.append(line);
            written += line.length();
        }
    }

    private static String formatMs(Integer ms) {
        if (ms == null) return "??:??";
        int totalSec = ms / 1000;
        int m = totalSec / 60;
        int s = totalSec % 60;
        return String.format("%02d:%02d", m, s);
    }

    private static String formatSec(int totalSec) {
        int m = totalSec / 60;
        int s = totalSec % 60;
        return String.format("%02d:%02d", m, s);
    }

    private static String nullToDash(String s) {
        return (s == null || s.isBlank()) ? "-" : s;
    }

    private static String nonEmpty(String prefix, String v) {
        return (v == null || v.isBlank()) ? "" : prefix + v;
    }

    /**
     * 从目标时长推算镜头数。与前端 shotCountToSeconds (shotCount × 8) 反向对齐。
     * 保底 3 个镜头,上限 20 个。
     */
    public static int computeShotCount(int totalSeconds) {
        int secondsPerShot = 8;
        return Math.max(3, Math.min(20, totalSeconds / secondsPerShot));
    }

    private static String truncate(String s, int maxChars) {
        if (s == null) return "";
        if (s.length() <= maxChars) return s;
        return s.substring(0, maxChars) + "...(已截断)";
    }
}
