package com.reels.module.ai.vision;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * M2 多引擎策略 · 单个视觉引擎的元信息(给前端 UI 展示)。
 *
 * <p>provider:</p>
 * <ul>
 *   <li>{@code qianwen-direct} — 直连阿里 DashScope compatible-mode</li>
 *   <li>{@code yunwu}          — 走 yunwu.ai OpenAI 兼容中转</li>
 *   <li>{@code stub}           — 本地回退,不发 HTTP</li>
 * </ul>
 *
 * <p>{@code available=false} 的引擎前端要灰掉且不能选中。
 * 目前判断标准是对应 provider 的 apiKey 是否已配置。</p>
 */
@Data
@AllArgsConstructor
public class VisionEngineDescriptor {
    private String code;
    private String label;
    private String provider;
    private String model;
    private String description;
    private boolean available;
}
