package com.reels.module.breakdown.service;

/**
 * P05 · AI 爆点分析提示词。
 *
 * <p>交给 Qwen-VL / GPT-4o 等视觉模型,输入是 N 张按时间顺序排列的关键帧,
 * 输出是 3-6 个爆点片段的结构化 JSON。每个爆点包含起止时间、五段式正文、标签、强度评分,
 * 对照参考图 {@code images/2.png} 的卡片布局。</p>
 */
public final class HotspotPrompt {

    private HotspotPrompt() {}

    /**
     * 构造完整提示词。
     *
     * @param durationSec 视频总时长(秒)
     * @param frameCount  模型看到的关键帧数量
     * @param frameGapMs  相邻关键帧的时间间隔(毫秒),即总时长 / 帧数
     */
    public static String build(double durationSec, int frameCount, long frameGapMs) {
        long totalMs = Math.max(0, Math.round(durationSec * 1000));
        return """
                你是一名资深短视频爆款拆解师,擅长在 MPV / 医美 / 教育 / 电商 / 地产 / 泛知识类短视频中
                识别"爆点片段"——即用户留存率骤升、情绪冲击强、信息密度高、或具备强转化引导的
                关键时间段。

                ⚠️⚠️⚠️ 最重要的硬约束(违反则整个输出作废):
                所有 JSON 字符串值内部一律禁止出现裸双引号字符 " ,无论是引用台词、
                强调词、画面文字、还是任何场景。需要表达"引用"语义时,统一用中文书名号 《》 替代。
                这条规则适用于 productDisplay / keyElements / contentStrategy / productionSkill /
                hotspotRelation / title / category 等所有字符串字段,没有任何例外。

                反例(错误,会导致 JSON 解析失败):
                  "hotspotRelation":"承接前段"说出"动作,推进至"承认"阶段"
                  "productDisplay":"画面文字"你终于说出口""
                正确写法:
                  "hotspotRelation":"承接前段《说出》动作,推进至《承认》阶段"
                  "productDisplay":"画面文字《你终于说出口》"

                我会按时间顺序给你 %d 张关键帧,它们从视频中等距采样,相邻两帧的时间间隔约为 %d 毫秒,
                视频总时长约 %d 毫秒。请通过画面内容、人物表情、镜头语言、构图节奏的变化推断爆点。

                请返回 3–6 个爆点,时间段互不重叠,时间数值必须落在 [0, %d] 毫秒区间内。
                严格输出下面这个 JSON 结构,禁止 markdown 代码围栏、禁止额外解释:

                {
                  "hotspots": [
                    {
                      "startMs": 25000,
                      "endMs":   35000,
                      "title":   "产品呈现",
                      "category":"产品呈现",
                      "productDisplay":  "一句话陈述镜头里实际出现了什么(画面内容本体)",
                      "keyElements":     "3-6 个空格分隔的关键词,来自画面/台词/道具",
                      "contentStrategy": "为什么这样拍,打的是什么心智,面向谁",
                      "productionSkill": "运镜/剪辑节奏/音效/光效/构图等制作手法",
                      "hotspotRelation": "本段如何承接或推进整支视频的主叙事脉络",
                      "tags": ["使用场景","户外","游乐场"],
                      "score": 88
                    }
                  ]
                }

                字段撰写要求:
                - category 取值建议:产品呈现 / 情绪共鸣 / 使用场景 / 痛点冲突 / 卖点爆破 / 金句升华 / CTA 引导
                - tags 2-4 个短标签,尽量来自 {钩子, 卖点, 情感, 冲突, 反转, 金句, CTA, 特写,
                  人物, 场景, 节奏, 痛点, 使用场景, 户外, 产品展示, 人群画像},允许新增
                - score 为爆点强度 0-100
                - 所有字段必须为简体中文,正文每段 20-80 字
                - 评估维度至少覆盖三条:① 前 3 秒钩子 ② 信息密度峰值 ③ 情感/痛点共鸣 ④ 转化引导

                ⚠️ JSON 合法性硬约束(违反将解析失败):
                - 任何字符串值内部禁止出现裸双引号 " 字符。需要引用台词/文案时,
                  一律使用中文书名号《》或方括号[]包裹,例如:
                    错误:"productDisplay":"画面浮现文字"你终于说出口""
                    正确:"productDisplay":"画面浮现文字《你终于说出口》"
                - 禁止字符串值内出现未转义的换行;如需分隔请用中文逗号或分号
                - 对象成员之间必须以英文逗号 , 分隔,严禁省略
                """.formatted(frameCount, frameGapMs, totalMs, totalMs);
    }
}
