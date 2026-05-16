package com.reels.module.ai.vision;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.reels.common.BusinessException;
import com.reels.common.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * OpenAI 兼容格式视觉分析 HTTP 客户端 · M2 多引擎策略。
 *
 * <p>{@link VisionEngineRegistry} 会拿到 preset 的 {@code baseUrl/apiKey/model}
 * 三元组后调用本类的 {@link #analyze} 方法,本类不关心 engine code 是什么。
 *
 * <p>历史:M1 阶段 QianwenVlEngine 直接把 HTTP + prompt + parseResponse 全塞在
 * 一个类里。M2 把这段抽成纯函数,让千问直连 / 云雾网关 / 未来任何 OpenAI 兼容
 * 厂商共用同一段代码,只需切换 baseUrl/apiKey/model。</p>
 */
@Slf4j
@Component
public class OpenAiCompatibleVisionClient {

    private static final String DEFAULT_PROMPT_TEMPLATE = """
            你是顶级短视频内容策略专家,擅长深度拆解爆款短视频。请仔细观察我给你的 %d 张连续关键帧(按时间顺序排列),对视频进行全维度深度解析。

            **输出规则(必须严格遵守)**:
            1. 返回纯 JSON 对象,不加 ```json 代码块标记,不加任何解释
            2. JSON 中每个分析模块的值都是 Markdown 富文本字符串
            3. Markdown 中用 ## 做子标题,用 **加粗** 标重点术语,用 - 做无序列表,用 1. 做有序列表
            4. 每个模块的分析内容必须在 400-800 字之间,要有深度、有洞察,不要泛泛而谈
            5. 所有分析必须紧扣画面内容,不要编造画面中没有的元素

            返回 JSON 结构:
            {
              "title": "一句话标题(≤10字)",
              "summary": "视频形式为\"XXX+XXX\"的XX类型视频。通过XXX手法,配以XXX,旨在XXX。(50-100字完整概括视频形式、内容策略和商业目标)",
              "tags": ["标签1","标签2",...] (10-15个精准标签,涵盖:内容类型、行业、情绪、受众、手法、平台),

              "basicInfo": "(Markdown 富文本) 必须包含以下所有子章节:\n## 视频形式\n判断视频类型(口播/Vlog/混剪/剧情/教程/带货等),分析其节奏特点和信息密度。\n## 吸睛方式(Hook)\n逐帧分析前3秒:视觉钩子(画面冲击力)、听觉钩子(音乐/音效/台词)、信息钩子(悬念/冲突/利益点)分别是什么,为什么有效。\n## 拍摄场景\n列出视频中出现的所有场景(室内/室外/航拍),分析场景切换节奏和空间叙事逻辑。\n## 视觉风格\n色调方案(暖调/冷调/高饱和等)、画面质感(电影感/生活感/高级感)、字幕设计(字体/位置/动效)。\n## 出镜人物\n人物数量、性别、年龄段、穿着风格、表现力评价、与目标受众的契合度。\n## 音乐与音效\n背景音乐类型和情绪(激昂/舒缓/紧张)、音效使用时机、声画同步分析、音乐对情绪推动的作用。",

              "scriptAnalysis": "(Markdown 富文本) 必须包含以下所有子章节:\n## 脚本 - 人物关系\n分析视频采用的话语模式(如\"导师对学生\"\"朋友对朋友\"\"销售对客户\"等),旁白/口播的角色定位(信息传递者/引导者/共情者),以及这种话语模式如何影响观众信任感。\n## 脚本 - 开篇\n详细拆解开头(0-3秒)的注意力抓取策略:开篇第一句话/第一个画面是什么?用了什么心理触发器(好奇心缺口/利益承诺/身份认同/反常识)?\n## 脚本 - 中段\n分析中段(约占视频60%%)的内容展开方式:信息点如何层层递进?用了哪些说服技巧(数据佐证/场景展示/对比论证/权威背书)?行动号召(CTA)出现在什么位置?画面中是否有按钮/弹窗/手势引导?\n## 脚本 - 尾段\n收尾方式(情感升华/利益收束/开放式结尾?),最后的行动号召是什么?如何制造紧迫感或稀缺感?\n## 脚本 - 点击分析\n分析点击率/完播率高的原因:哪些元素驱动了\"价值塑造\",哪些制造了\"低门槛\"的获取感?如果有价格锚点,分析其\"价值/价格\"反差如何刺激行动。\n## 脚本 - 转化理由分析\n用户转化的核心心理由有哪几点?用编号列表逐条说明(如:1.情感满足 2.稀缺焦虑 3.投资属性...)。\n\n## 分镜表\n\n| 时间范围 | 持续时长 | 脚本文案 | 文案解读 | 画面描述 | 镜头景别 | 运镜 | 音效 | 角色 |\n|---|---|---|---|---|---|---|---|---|\n\n请根据关键帧推断完整的分镜时间线。要求:\n- 至少拆分为 6-10 行(覆盖视频全程)\n- 「脚本文案」列填写该时段的口播/字幕原文(根据画面推断)\n- 「文案解读」列用 30-50 字解读该段文案的策略意图\n- 「画面描述」列描述具体画面内容(人物动作+场景+道具)\n- 「镜头景别」从 远景/全景/中景/近景/特写 中选择\n- 「运镜」从 固定/跟随/推拉/摇移/航拍/手持 中选择\n- 「音效」描述该时段的声音元素(BGM类型+人声+环境音)\n- 「角色」描述该时段出镜的角色",

              "videoElements": "(Markdown 富文本) 必须包含以下所有子章节:\n## 视觉元素清单\n逐一列出画面中的视觉处理手法:贴纸/表情包/箭头/圈标/画中画/分屏/字幕条/logo水印/进度条等,分析每个元素的功能(引导注意力/强化信息/制造节奏感)。\n## 转场与剪辑节奏\n画面切换频率(每秒几次cut)、转场手法(硬切/叠化/缩放/滑动/遮挡转场)、剪辑节奏与音乐的配合关系。\n## 用户互动设计\n哪些元素引导用户行为?点赞引导(情感共鸣点)、评论引导(争议话题/提问)、关注引导(系列预告/人设吸引)、收藏引导(实用价值/教程性质)。\n## 留存与完播率预测\n从「信息密度」「悬念设置」「节奏变化」「视觉刺激频率」四个维度分析完播率表现,判断用户在哪些时间点最容易流失,哪些设计有助于看完全片。\n## 传播与分享潜力\n分析该视频是否具备「社交货币」属性:用户会出于什么动机转发(炫耀/实用/共鸣/猎奇)?评论区可能出现哪些热门话题?\n## 重播价值\n视频是否有值得反复观看的设计(信息密度大/彩蛋/教程步骤)?第二遍观看时用户会注意到什么新细节?",

              "reverseAnalysis": "(Markdown 富文本) 必须包含以下所有子章节:\n## 立意选题\n用 100-150 字分析选题策略:核心主题是什么?为什么这个话题能引起目标人群共鸣?它精准抓住了哪个社会情绪或群体焦虑?提供一个概括公式,如\"[目标城市] + [核心痛点] + [解决方案] + [超预期价格]\"。\n## 情感钩子\n用列表逐一拆解视频埋设的每个情感触发点,格式如下:\n- **向往与渴望:** 通过展示XXX画面,激发观众对XXX的向往(具体到画面)\n- **焦虑缓解:** \"XXX\"这句话直接缓解了XXX的焦虑(引用具体文案)\n- **价值感与捡漏心理:** \"XXX\"制造了XXX的认知反差(分析价格锚点)\n- **社会认同:** \"XXX\"利用从众心理(分析具体手法)\n(根据实际内容增减条目,至少4个)\n## 价值传递\n视频传递的核心信息是什么?(用一段话概括)它如何同时满足情感需求和理性需求?\n## 逆向分析\n- **写作材料拆解:**\n  - **情绪符号:** 逐一列出视频使用的情绪触发元素,格式:情绪类型(对应画面/台词)\n  - **修辞手法:** 逐一列出使用的修辞技巧,格式:手法名称(\"引用具体文案/画面\"),如 夸张(\"崛起了\")、对比(\"比北京低8度\")、设问(\"不是云南,不是三亚\")、数据列举(23度、31万、8000万游客)\n## 复刻评估\n- **难度评级:** 简单/中等/困难\n- **设备需求:** 拍摄设备清单\n- **团队配置:** 最少需要几人、各负责什么\n- **制作周期:** 预计耗时\n- **成本预估:** 大致费用范围\n- **关键技能:** 需要掌握哪些核心能力\n- **复刻步骤:** 用编号列表给出 5-8 步可执行的复刻流程",

              "audienceAnalysis": "(Markdown 富文本) 必须包含以下所有子章节:\n## 目标人群画像\n- **年龄段:** XX-XX岁\n- **性别倾向:** 男性为主/女性为主/均衡\n- **地域特征:** 一线城市/新一线/二三线,具体城市群\n- **收入水平:** 月收入范围\n- **兴趣标签:** 5-8个兴趣关键词\n- **身份标签:** 2-3个典型身份(如:职场白领/宝妈/投资者)\n\n## 痛点·痒点·爽点描述\n- **痛点:** 用50-80字详细描述目标用户当前面临的核心困扰,要具体到场景(如\"北京夏天又热又闷,周末和假期无处可去,房价高昂难以负担改善型住房\")\n- **痒点:** 用50-80字描述用户内心渴望但尚未实现的理想状态(如\"渴望拥有一个面朝大海的房子,享受诗和远方的田园牧歌式生活\")\n- **爽点:** 用50-80字描述视频如何让用户瞬间获得满足感(如\"发现原来实现梦想的门槛如此之低,不仅解决痛点还能获得额外价值\")\n\n## 人群 - 生活场景\n列出 3-5 个目标用户会被这个视频打动的具体生活场景(如:周末自驾游、暑期长假家庭度假、退休后养老...)。\n\n## 产品卖点挖掘\n- **一级类目:** XXX\n- **二级类目:** XXX\n- **产品 - 卖点属性:** 用加粗列出核心卖点维度,如 **地域**(XXX)、**价格**(XXX)、**功效功能**(XXX)、**环境**(XXX)、**配套**(XXX)\n- **产品 - 具体卖点:** 用编号列表逐条说明,每条格式为\"**卖点名:** 具体描述\",至少列出 6-8 个\n- **产品 - 促销手段:** 分析视频本身作为促销工具的策略:信息差、价格锚定、限时紧迫感、利益点前置等\n\n## 购买动机\n用户转化的核心心理由有三点:\n1. **情感满足:** XXX\n2. **理性价值:** XXX\n3. **XXX属性:** XXX\n(根据实际内容调整条目)",

              "direction": "(Markdown 富文本) 必须包含以下所有子章节:\n## 拍摄方向\n提供 2-3 个具体的新拍摄方向,每个方向用 50-80 字描述具体做法。不要泛泛而谈,要给出可执行的创意,如\"拍摄一个北京一家人的真实Vlog,记录他们从看房到最终在海边过周末的完整故事\"。\n## 优化方向\n针对当前视频的不足,提出 2-3 条具体可操作的优化建议,每条包含:\n1. **问题描述:** 当前视频的具体问题\n2. **优化方案:** 如何改进,要具体到操作层面\n## 传播建议\n1. **精准投放:** 推荐平台(抖音/小红书/视频号等)、定向人群标签、投放时段\n2. **话题营销:** 建议 3-5 个相关话题标签,如 #北京开车2小时的夏天#\n3. **KOL合作:** 建议合作的KOL类型和合作形式\n## 集思广益 - 标题党改造\n提供 3-5 个更具吸引力的视频标题/文案选项,要求:\n- 每个标题都使用不同的钩子策略(好奇/恐惧/利益/身份)\n- 标题带有口语化、情绪化特征\n- 用引号包裹,每个单独一行,标注使用的策略\n## 短视频切片策略\n概述如何将本视频拆分为多条独立短视频,每条包含:\n- **切片名称** (时长) - 内容切入点,配文建议。\n(至少提供3条切片方案)\n## 系列化构思\n可延伸的系列内容方向和变现路径建议"
            }

            再次强调:只返回 JSON 对象本身,不要加 markdown 代码块标记,不要加任何解释文字。每个模块务必详细、有深度、紧扣画面内容。
            """;

    /**
     * URL 模式专用 prompt：复用 DEFAULT_PROMPT_TEMPLATE 的完整分析 schema，
     * 仅将"我给你的 %d 张连续关键帧(按时间顺序排列)"替换为"我给你的视频"，
     * 去掉 %d 格式占位符，URL 模式无需 String.format。
     */
    private static final String URL_MODE_PROMPT = DEFAULT_PROMPT_TEMPLATE
            .replace("我给你的 %d 张连续关键帧(按时间顺序排列)", "我给你的视频");

    private static final String STABLE_PROMPT_TEMPLATE = """
            你是短视频内容分析师。请基于我给你的 %d 张连续关键帧做深度但精炼的分析。

            只返回一个合法 JSON 对象，不要使用 markdown 代码块，不要添加解释文字。
            所有长文本字段可以使用 Markdown 小标题和列表，但必须控制长度，避免超长输出。

            JSON 字段必须包含：
            {
              "title": "16 字以内标题",
              "summary": "80-140 字概括视频形式、内容策略、目标受众和转化目标",
              "tags": ["8-12 个精准标签"],
              "scene": "主要场景",
              "mood": "情绪氛围",
              "videoType": "口播/Vlog/混剪/剧情/教程/带货/其他",
              "hasPerson": true,
              "basicInfo": "Markdown,120-220 字,包含视频形式、Hook、场景、视觉风格、人物",
              "scriptAnalysis": "Markdown,180-320 字,包含开篇/中段/尾段/转化理由,并给出 3-5 行简短分镜表",
              "videoElements": "Markdown,120-220 字,分析字幕、贴纸、转场、剪辑节奏、互动设计、完播率",
              "reverseAnalysis": "Markdown,160-260 字,分析选题、情感钩子、价值传递、复刻难度和步骤",
              "audienceAnalysis": "Markdown,160-260 字,分析目标人群、痛点痒点爽点、产品卖点、购买动机",
              "direction": "Markdown,160-260 字,给出拍摄优化、传播建议、标题方向、切片策略"
            }

            分析必须紧扣画面，不要编造关键帧中无法判断的信息。总输出控制在 2500 个汉字以内。
            """;

    private static final String STABLE_URL_PROMPT = STABLE_PROMPT_TEMPLATE
            .replace("我给你的 %d 张连续关键帧", "我给你的视频");

    private final ObjectMapper objectMapper = new ObjectMapper();

    public VisionResult analyze(String baseUrl,
                                String apiKey,
                                String model,
                                List<String> framesBase64,
                                String prompt) {
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("[vision/openai] api key missing baseUrl={} model={}", baseUrl, model);
            throw ErrorCode.DASHSCOPE_KEY_MISSING.toException();
        }
        if (framesBase64 == null || framesBase64.isEmpty()) {
            log.warn("[vision/openai] no frames given, abort baseUrl={} model={}", baseUrl, model);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }

        long t0 = System.currentTimeMillis();
        int frameCount = framesBase64.size();
        String effectivePrompt = (prompt != null && !prompt.isBlank())
                ? prompt
                : String.format(STABLE_PROMPT_TEMPLATE, frameCount);

        ObjectNode payload = buildPayload(model, framesBase64, effectivePrompt);
        String payloadJson = serializePayload(payload);
        long payloadBytes = payloadJson.getBytes(StandardCharsets.UTF_8).length;

        log.info("[vision/openai] analyze start: baseUrl={} model={} frames={} payloadBytes={} keyMask={}",
                baseUrl, model, frameCount, payloadBytes, mask(apiKey));

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(180_000);

        RestClient client = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .requestFactory(factory)
                .build();

        String rawResponse = callWithRetry(client, payloadJson, baseUrl, model, payloadBytes);
        long latency = System.currentTimeMillis() - t0;
        log.info("[vision/openai] analyze done: baseUrl={} model={} latencyMs={} respLen={}",
                baseUrl, model, latency, rawResponse.length());
        return parseResponse(rawResponse, model, latency);
    }

    /**
     * URL 模式：直接传视频 presigned URL，跳过本地提帧步骤。
     *
     * <p>要求 videoUrl 必须公网可访问（生产 COS/OSS presigned URL 可用；本地 MinIO 不可用）。</p>
     *
     * @param fps 提帧频率（API 侧），范围 0.1~10，推荐 2.0
     */
    public VisionResult analyzeByUrl(String baseUrl,
                                     String apiKey,
                                     String model,
                                     String videoUrl,
                                     float fps,
                                     String prompt) {
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("[vision/openai/url] api key missing baseUrl={} model={}", baseUrl, model);
            throw ErrorCode.DASHSCOPE_KEY_MISSING.toException();
        }
        if (videoUrl == null || videoUrl.isBlank()) {
            log.warn("[vision/openai/url] videoUrl is empty baseUrl={} model={}", baseUrl, model);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }

        long t0 = System.currentTimeMillis();
        String effectivePrompt = (prompt != null && !prompt.isBlank()) ? prompt : STABLE_URL_PROMPT;

        log.info("[vision/openai/url] analyze start: baseUrl={} model={} fps={} keyMask={}",
                baseUrl, model, fps, mask(apiKey));

        ObjectNode payload = buildUrlPayload(model, videoUrl, fps, effectivePrompt);
        String payloadJson = serializePayload(payload);
        long payloadBytes = payloadJson.getBytes(StandardCharsets.UTF_8).length;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(180_000);

        RestClient client = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .requestFactory(factory)
                .build();

        String rawResponse = callWithRetry(client, payloadJson, baseUrl, model, payloadBytes);
        long latency = System.currentTimeMillis() - t0;
        log.info("[vision/openai/url] analyze done: baseUrl={} model={} latencyMs={} respLen={}",
                baseUrl, model, latency, rawResponse.length());
        return parseResponse(rawResponse, model, latency);
    }

    /**
     * 发送 HTTP 请求，失败时自动重试一次（仅限 SocketException 等连接级错误）。
     * 失败时抛 BusinessException，携带真实错误描述，让上层 failTask 写入 DB。
     */
    private String callWithRetry(RestClient client, String payloadJson, String baseUrl, String model, long payloadBytes) {
        RestClientException lastErr = null;
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                String resp = client.post()
                        .uri("/chat/completions")
                        .body(payloadJson)
                        .retrieve()
                        .body(String.class);
                if (resp == null || resp.isBlank()) {
                    log.error("[vision/openai] empty response attempt={} baseUrl={} model={}", attempt, baseUrl, model);
                    throw new BusinessException(ErrorCode.AI_PROCESS_FAILED.code(), "视觉 API 返回空响应");
                }
                return resp;
            } catch (BusinessException be) {
                throw be;
            } catch (RestClientException e) {
                lastErr = e;
                boolean retryable = isRetryable(e);
                log.warn("[vision/openai] attempt {}/2 failed retryable={} baseUrl={} model={} payloadBytes={} err={}",
                        attempt, retryable, baseUrl, model, payloadBytes, e.getMessage());
                if (attempt < 2 && retryable) {
                    try { Thread.sleep(3_000); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
                } else {
                    break;
                }
            }
        }
        log.error("[vision/openai] all attempts failed baseUrl={} model={} payloadBytes={}",
                baseUrl, model, payloadBytes, lastErr);
        String detail = extractDetail(lastErr);
        throw new BusinessException(ErrorCode.AI_PROCESS_FAILED.code(), "视觉 API 请求失败: " + detail);
    }

    private static boolean isRetryable(RestClientException e) {
        Throwable cause = e.getCause();
        String detail = nestedMessage(e);
        return cause instanceof SocketException
                || detail.contains("Unexpected end of file")
                || detail.contains("Error writing request body")
                || detail.contains("Connection reset")
                || detail.contains("Broken pipe");
    }

    private static String extractDetail(RestClientException e) {
        if (e == null) return "unknown";
        if (e instanceof RestClientResponseException rce) {
            String body = rce.getResponseBodyAsString();
            if (body != null && !body.isBlank()) {
                body = body.length() > 500 ? body.substring(0, 500) + "..." : body;
                return "HTTP " + rce.getStatusCode().value() + " " + body;
            }
            return "HTTP " + rce.getStatusCode().value();
        }
        Throwable cause = e.getCause();
        String msg = cause != null && cause.getMessage() != null ? cause.getMessage() : e.getMessage();
        return msg != null ? msg : e.getClass().getSimpleName();
    }

    private static String nestedMessage(Throwable t) {
        StringBuilder sb = new StringBuilder();
        Throwable cur = t;
        while (cur != null) {
            if (cur.getMessage() != null) {
                if (!sb.isEmpty()) sb.append(" | ");
                sb.append(cur.getMessage());
            }
            cur = cur.getCause();
        }
        return sb.toString();
    }

    private String serializePayload(ObjectNode payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            log.error("[vision/openai] payload serialize failed", e);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
    }

    private ObjectNode buildPayload(String model, List<String> frames, String promptText) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("model", model);
        root.put("max_tokens", 4096);

        ArrayNode messages = root.putArray("messages");
        ObjectNode userMsg = messages.addObject();
        userMsg.put("role", "user");

        ArrayNode content = userMsg.putArray("content");
        for (String b64 : frames) {
            ObjectNode imagePart = content.addObject();
            imagePart.put("type", "image_url");
            ObjectNode imageUrl = imagePart.putObject("image_url");
            imageUrl.put("url", "data:image/jpeg;base64," + b64);
        }
        ObjectNode textPart = content.addObject();
        textPart.put("type", "text");
        textPart.put("text", promptText);

        return root;
    }

    private VisionResult parseResponse(String rawResponse, String model, long latencyMs) {
        VisionResult result = new VisionResult();
        result.setRawResponse(rawResponse);

        try {
            JsonNode root = objectMapper.readTree(rawResponse);

            int totalTokens = root.path("usage").path("total_tokens").asInt(0);
            JsonNode choices = root.path("choices");
            if (!choices.isArray() || choices.isEmpty()) {
                log.warn("[vision/openai] no choices in response model={}", model);
                result.setTags(new ArrayList<>());
                result.setSummary("[parse error] no choices");
                result.setCostMeta(costJson(totalTokens, latencyMs, model, tokenCost(totalTokens), true));
                return result;
            }

            // 检测 finish_reason：length 表示输出被 max_tokens 截断
            String finishReason = choices.get(0).path("finish_reason").asText("stop");
            boolean truncated = "length".equals(finishReason);
            if (truncated) {
                log.warn("[vision/openai] output TRUNCATED (finish_reason=length), model={} totalTokens={}. " +
                        "Consider increasing max_tokens or simplifying prompt.", model, totalTokens);
            }

            String contentText = choices.get(0).path("message").path("content").asText("").trim();
            contentText = stripMarkdownFence(contentText);

            JsonNode parsed;
            try {
                parsed = objectMapper.readTree(contentText);
            } catch (Exception jsonErr) {
                // JSON 解析失败 — 如果是截断导致的，尝试修复
                if (truncated) {
                    String repaired = repairTruncatedJson(contentText);
                    if (repaired != null) {
                        log.info("[vision/openai] successfully repaired truncated JSON, model={}", model);
                        try {
                            parsed = objectMapper.readTree(repaired);
                            // 修复成功 — 关键:用重新序列化的串入库,
                            // 避免 repaired 本身或 readTree 容忍的尾部残留破坏 JSONB
                            result.setContentJson(serializeForJsonb(parsed));
                            populateFromParsed(result, parsed);
                            result.setCostMeta(costJson(totalTokens, latencyMs, model, tokenCost(totalTokens), false));
                            return result;
                        } catch (Exception repairErr) {
                            log.warn("[vision/openai] repaired JSON still invalid, model={}", model);
                        }
                    }
                }
                log.warn("[vision/openai] content not valid JSON, fallback to summary-only. model={} truncated={} content={}",
                        model, truncated,
                        contentText.length() > 200 ? contentText.substring(0, 200) + "..." : contentText);
                result.setSummary(contentText);
                // contentJson 不设置(留 null)：非 JSON 文本不能写入 JSONB 列
                result.setContentJson(null);
                result.setTags(new ArrayList<>());
                result.setCostMeta(costJson(totalTokens, latencyMs, model, tokenCost(totalTokens), true));
                return result;
            }

            // 不能直接存 contentText:Jackson 默认 readTree 只取首个完整 JSON 值,
            // 后续的 ",{...}" 或多余字符会被忽略,但原文一旦写入 JSONB 列,
            // PostgreSQL 严格校验"单一 JSON 值"就会报 Expected end of input, but found ","。
            // 这里把已解析的 JsonNode 重新序列化,确保入库的是一份干净的单值 JSON。
            result.setContentJson(serializeForJsonb(parsed));
            populateFromParsed(result, parsed);
            result.setCostMeta(costJson(totalTokens, latencyMs, model, tokenCost(totalTokens), false));
            return result;
        } catch (Exception e) {
            log.error("[vision/openai] parse failure model={}", model, e);
            result.setTags(new ArrayList<>());
            result.setSummary("[parse error] " + e.getMessage());
            result.setCostMeta(costJson(0, latencyMs, model, 0d, true));
            return result;
        }
    }

    /** 从已解析的 JSON 节点填充 VisionResult 字段。 */
    private void populateFromParsed(VisionResult result, JsonNode parsed) {
        result.setTitle(parsed.path("title").asText(null));
        result.setSummary(parsed.path("summary").asText(""));
        result.setScene(parsed.path("scene").asText(null));
        result.setMood(parsed.path("mood").asText(null));
        result.setVideoType(parsed.path("videoType").asText(null));
        result.setHasPerson(parsed.path("hasPerson").asBoolean(false));

        List<String> tags = new ArrayList<>();
        JsonNode tagsNode = parsed.path("tags");
        if (tagsNode.isArray()) {
            tagsNode.forEach(t -> tags.add(t.asText()));
        }
        result.setTags(tags);
    }

    /**
     * 尝试修复被 max_tokens 截断的 JSON。
     *
     * <p>策略：找到最后一个完整的顶层 key-value 对的结束位置，
     * 截断后面不完整的部分，然后关闭 JSON 对象。</p>
     *
     * @return 修复后的 JSON 字符串，无法修复时返回 null
     */
    /**
     * 把 JsonNode 序列化成入 JSONB 列安全的单值字符串。
     * 若序列化失败(理论上不可能,但兜底),返回 null 让上层走非 JSON 分支。
     */
    private String serializeForJsonb(JsonNode parsed) {
        try {
            return objectMapper.writeValueAsString(parsed);
        } catch (Exception e) {
            log.warn("[vision/openai] re-serialize parsed JSON failed: {}", e.getMessage());
            return null;
        }
    }

    private String repairTruncatedJson(String text) {
        if (text == null || !text.startsWith("{")) return null;

        // 定位已知的顶层 section key，从后往前找到最后一个完整写入的 section
        String[] knownKeys = {"title", "summary", "tags", "basicInfo", "scriptAnalysis",
                "videoElements", "reverseAnalysis", "audienceAnalysis", "direction"};

        int lastCompleteEnd = -1;
        for (String key : knownKeys) {
            // 找这个 key 对应的 value 起始位置
            String pattern = "\"" + key + "\"";
            int keyIdx = text.indexOf(pattern);
            if (keyIdx < 0) continue;

            // 找到冒号后面的值
            int colonIdx = text.indexOf(':', keyIdx + pattern.length());
            if (colonIdx < 0) continue;

            // 根据值的类型（string/array/object）找到值的结束位置
            int valueStart = colonIdx + 1;
            while (valueStart < text.length() && Character.isWhitespace(text.charAt(valueStart))) {
                valueStart++;
            }
            if (valueStart >= text.length()) continue;

            char firstChar = text.charAt(valueStart);
            int valueEnd = -1;

            if (firstChar == '"') {
                // 字符串值：找到匹配的结束引号（跳过转义）
                valueEnd = findStringEnd(text, valueStart);
            } else if (firstChar == '[') {
                // 数组值：找匹配的 ]
                valueEnd = findMatchingBracket(text, valueStart, '[', ']');
            } else if (firstChar == '{') {
                // 对象值：找匹配的 }
                valueEnd = findMatchingBracket(text, valueStart, '{', '}');
            } else {
                // 数字/bool/null：找到下一个逗号或 }
                int nextComma = text.indexOf(',', valueStart);
                int nextBrace = text.indexOf('}', valueStart);
                if (nextComma > 0) valueEnd = nextComma - 1;
                else if (nextBrace > 0) valueEnd = nextBrace - 1;
            }

            if (valueEnd > 0 && valueEnd > lastCompleteEnd) {
                lastCompleteEnd = valueEnd;
            }
        }

        if (lastCompleteEnd <= 0) return null;

        // 截取到最后一个完整 value 结束，跳过可能的逗号，关闭 JSON
        String repaired = text.substring(0, lastCompleteEnd + 1).stripTrailing();
        if (repaired.endsWith(",")) {
            repaired = repaired.substring(0, repaired.length() - 1);
        }
        repaired = repaired + "\n}";

        return repaired;
    }

    /** 找到 JSON 字符串值的结束引号位置（处理转义）。 */
    private static int findStringEnd(String text, int openQuoteIdx) {
        for (int i = openQuoteIdx + 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                i++; // 跳过转义字符
            } else if (c == '"') {
                return i;
            }
        }
        return -1; // 未闭合
    }

    /** 找到匹配的闭合括号位置（处理嵌套和字符串内的括号）。 */
    private static int findMatchingBracket(String text, int openIdx, char open, char close) {
        int depth = 0;
        boolean inString = false;
        for (int i = openIdx; i < text.length(); i++) {
            char c = text.charAt(i);
            if (inString) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    inString = false;
                }
            } else {
                if (c == '"') {
                    inString = true;
                } else if (c == open) {
                    depth++;
                } else if (c == close) {
                    depth--;
                    if (depth == 0) return i;
                }
            }
        }
        return -1; // 未匹配
    }

    /** URL 模式 payload：video_url 类型 + fps 参数。 */
    private ObjectNode buildUrlPayload(String model, String videoUrl, float fps, String promptText) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("model", model);
        root.put("max_tokens", 4096);

        ArrayNode messages = root.putArray("messages");
        ObjectNode userMsg = messages.addObject();
        userMsg.put("role", "user");

        ArrayNode content = userMsg.putArray("content");
        ObjectNode videoPart = content.addObject();
        videoPart.put("type", "video_url");
        ObjectNode videoUrlObj = videoPart.putObject("video_url");
        videoUrlObj.put("url", videoUrl);
        videoPart.put("fps", fps);

        ObjectNode textPart = content.addObject();
        textPart.put("type", "text");
        textPart.put("text", promptText);

        return root;
    }

    private static String stripMarkdownFence(String text) {
        if (text.startsWith("```")) {
            int firstNl = text.indexOf('\n');
            int lastFence = text.lastIndexOf("```");
            if (firstNl > 0 && lastFence > firstNl) {
                return text.substring(firstNl + 1, lastFence).trim();
            }
        }
        return text;
    }

    /** 粗略 token cost 估值,实际价格因模型而异,M4 看板再做精细化。 */
    private static double tokenCost(int totalTokens) {
        return totalTokens * 0.00002;
    }

    private static String costJson(int tokens, long latencyMs, String model, double costCny, boolean parseError) {
        return String.format(
                "{\"tokens\":%d,\"latency_ms\":%d,\"api_cost_cny\":%.4f,\"model\":\"%s\",\"stub\":false%s}",
                tokens, latencyMs, costCny, model,
                parseError ? ",\"parse_error\":true" : "");
    }

    private static String mask(String key) {
        if (key == null || key.length() < 8) return "***";
        return key.substring(0, 4) + "***" + key.substring(key.length() - 4);
    }
}
