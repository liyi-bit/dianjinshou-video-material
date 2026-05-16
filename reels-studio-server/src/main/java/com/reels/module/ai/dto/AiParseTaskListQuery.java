package com.reels.module.ai.dto;

import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * M2-Sprint3(F2 qa→be)· GET /api/v1/assets/ai-parse/tasks query 参数。
 */
@Data
public class AiParseTaskListQuery {
    /**
     * 逗号分隔的 status 白名单 · 允许 pending / running / completed / failed / cancelled。
     * 不传或空字符串 → 默认只返 pending + running + failed(活跃集合 · qa 推荐默认值)。
     */
    @Pattern(regexp = "[a-z,]*", message = "status 非法")
    private String status;

    /**
     * P3.6 · 逗号分隔的 level 白名单 · 允许 P0/P1/P2/P3/CAPTURE。
     * 不传 → 不过滤(返回全部任务,前端「全部」tab 用)。
     * 传 'CAPTURE' → 只返浏览器插件采集任务。
     * 传 'P1,P2,P3' → 只返 AI 解析任务。
     */
    @Pattern(regexp = "[A-Za-z0-9_,]*", message = "level 非法")
    private String level;

    private Integer page;
    private Integer pageSize;
}
