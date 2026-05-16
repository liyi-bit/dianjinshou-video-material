package com.reels.module.script.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * M2-002 内置脚本模板注册表。
 *
 * 本 TASK 硬编码 3 个 MVP 模板(koubo/tandian/ceping),M3+ 考虑改 DB 存储。
 * 返回结构:JSON 数组,每个 shot 字段与 A4 契约一致。
 */
@Component
public class ScriptTemplateRegistry {

    private final ObjectMapper objectMapper;
    private final Map<String, TemplateDef> templates;

    public ScriptTemplateRegistry(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        Map<String, TemplateDef> map = new LinkedHashMap<>();
        map.put("koubo_3shot", new TemplateDef(
            "口播 3 分镜",
            "口播",
            new Object[][]{
                {1, "开场钩子", "0:00-0:05", "主播正面特写", "【开场钩子,1 句话抓眼球】", "快剪起势", 5, "特写", "固定", "BGM 起", ""},
                {2, "主体内容", "0:05-0:40", "中近景 + 文字贴图", "【核心观点 3-5 句】", "关键词贴图", 35, "中近景", "轻推", "节奏点", ""},
                {3, "结尾 CTA", "0:40-0:50", "回到正面 + 定格", "【关注 / 点赞 / 评论】", "定格 + 关注动画", 10, "特写", "固定", "收尾音效", ""}
            }
        ));
        map.put("tandian_5shot", new TemplateDef(
            "探店 5 分镜",
            "探店",
            new Object[][]{
                {1, "到店画面", "0:00-0:05", "店铺门头全景", "【今天带大家来这家...】", "", 5, "全景", "推", "环境声", ""},
                {2, "环境展示", "0:05-0:15", "店内环境 pan", "【店内环境简述】", "", 10, "中景", "摇", "背景乐", ""},
                {3, "招牌菜品", "0:15-0:35", "菜品特写 + 出餐", "【招牌菜 / 服务亮点】", "", 20, "特写", "升格", "ASMR", ""},
                {4, "体验感受", "0:35-0:55", "品尝 / 试用反应", "【真实体验点评】", "", 20, "近景", "固定", "", ""},
                {5, "总结 CTA", "0:55-1:05", "店铺门头回访", "【地址 / 营业时间】", "", 10, "全景", "拉", "", ""}
            }
        ));
        map.put("ceping_4shot", new TemplateDef(
            "产品测评 4 分镜",
            "测评",
            new Object[][]{
                {1, "产品亮相", "0:00-0:05", "产品特写 360 度", "【今天测评这款...】", "", 5, "特写", "环绕", "", ""},
                {2, "参数对比", "0:05-0:25", "对比图 / 规格贴图", "【关键参数 / 同类对比】", "", 20, "全景", "固定", "", ""},
                {3, "真实体验", "0:25-0:55", "使用场景", "【3 个核心体验点】", "", 30, "中景", "跟", "", ""},
                {4, "结论", "0:55-1:05", "产品定格 + 评分", "【推荐度 / 购买建议】", "", 10, "特写", "固定", "", ""}
            }
        ));
        this.templates = Map.copyOf(map);
    }

    public boolean exists(String key) {
        return templates.containsKey(key);
    }

    public TemplateDef get(String key) {
        return templates.get(key);
    }

    /** 构造 shots 的 JsonNode 数组 · service 层用于 insert. */
    public ArrayNode buildShotsJson(String key) {
        TemplateDef def = templates.get(key);
        if (def == null) {
            throw new IllegalArgumentException("template not found: " + key);
        }
        ArrayNode arr = objectMapper.createArrayNode();
        for (Object[] row : def.shotRows) {
            ObjectNode shot = objectMapper.createObjectNode();
            shot.put("index",     (int) row[0]);
            shot.put("title",     (String) row[1]);
            shot.put("timeRange", (String) row[2]);
            shot.put("visual",    (String) row[3]);
            shot.put("voiceover", (String) row[4]);
            shot.put("notes",     (String) row[5]);
            ObjectNode params = objectMapper.createObjectNode();
            params.put("duration", (int) row[6]);
            params.put("scene",    (String) row[7]);
            params.put("camera",   (String) row[8]);
            params.put("sfx",      (String) row[9]);
            params.put("props",    (String) row[10]);
            shot.set("params", params);
            shot.set("assetRefs", objectMapper.createArrayNode());
            arr.add(shot);
        }
        return arr;
    }

    public static class TemplateDef {
        public final String label;
        public final String defaultCategory;
        public final Object[][] shotRows;

        TemplateDef(String label, String defaultCategory, Object[][] shotRows) {
            this.label = label;
            this.defaultCategory = defaultCategory;
            this.shotRows = shotRows;
        }
    }
}
