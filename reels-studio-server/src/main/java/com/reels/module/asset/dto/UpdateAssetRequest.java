package com.reels.module.asset.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * PATCH /api/v1/assets/{id} 请求体。字段白名单 = {title, notes}。
 * null 字段跳过,允许部分更新。
 */
@Data
public class UpdateAssetRequest {

    @Size(min = 1, max = 200, message = "标题长度需在 1~200 之间")
    private String title;

    @Size(max = 4000, message = "备注长度上限 4000")
    private String notes;
}
