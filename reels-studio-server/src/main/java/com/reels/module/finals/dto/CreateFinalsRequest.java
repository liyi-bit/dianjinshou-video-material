package com.reels.module.finals.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * POST /api/v1/finals 请求体。
 */
@Data
public class CreateFinalsRequest {

    @NotBlank
    @Size(max = 500)
    private String title;

    private String description;

    private Long scriptId;       // 可选

    @NotNull
    private Long videoAssetId;

    private Long coverAssetId;   // 可选

    private List<Long> usedAssetIds;  // 修订 8 素材引用列表,可选,去重后批量写
}
