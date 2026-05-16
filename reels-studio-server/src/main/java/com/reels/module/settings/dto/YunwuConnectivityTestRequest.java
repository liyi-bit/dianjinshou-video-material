package com.reels.module.settings.dto;

import lombok.Data;

/**
 * POST /api/v1/settings/ai-model/yunwu/test 请求体。
 *
 * <p>允许超管在不点"保存修改"的情况下,用页面当前的云雾 Key + 开关先做一次连通测试。
 * 字段均可选:全部不传(空对象) = 按 DB 保存值测(保持与历史行为兼容)。</p>
 */
@Data
public class YunwuConnectivityTestRequest {

    /** 可选:页面当前输入的云雾 API Key。空/未传/全脱敏 = 回退到 DB 保存值。 */
    private String yunwuApiKey;

    /** 可选:页面当前"启用手动 Key"开关状态。null = 回退到 DB 保存值。 */
    private Boolean yunwuManualKeyEnabled;
}
