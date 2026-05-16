package com.reels.module.finals.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * PUT /api/v1/finals/{id} 请求体。
 * 至少一个字段非 null 才合法(service 层校验)。
 * coverAssetId 显式传 null 可清空封面。
 */
@Data
public class UpdateFinalsRequest {

    @Size(max = 500)
    private String title;

    private String description;

    /** null 表示「未提供」(patch 语义);JSON 中显式传 null 表示「清空封面」。 */
    private Long coverAssetId;

    /** 标记 coverAssetId 是否显式设为 null(由 Controller 注入)。 */
    private boolean coverAssetIdPresent;
}
