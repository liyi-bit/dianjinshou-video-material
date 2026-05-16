package com.reels.module.notification.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

/**
 * notification.payload jsonb 列的结构化 POJO。
 *
 * @JsonIgnoreProperties(ignoreUnknown=true) 向前兼容:M2+ 扩展新字段时,旧 DB 行
 * 反序列化不会炸。字段按 type 约定:
 *   - type='capture'  → assetId + sourceUrl(M1-014 URL 导入)
 *   - type='review'   → reviewerId + scriptId(M2 script review)
 *   - type='system'   → error(M3 AI / capture worker 失败)
 *   - type='mention'  → M2 UX-10 协作 @mention
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class NotificationPayload {
    private Long assetId;
    private String sourceUrl;
    private Long reviewerId;
    private Long scriptId;
    private String error;
}
