package com.reels.module.review.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class VerdictRequest {
    @NotBlank(message = "verdict required")
    @Pattern(regexp = "approved|conditional|rejected", message = "verdict 非法")
    private String verdict;

    @Size(max = 2000)
    private String summary;

    /** V29 · 审核评分 1-5,可空。仅成片审核需传,脚本可不传。 */
    @Min(value = 1, message = "score 须在 1-5 之间")
    @Max(value = 5, message = "score 须在 1-5 之间")
    private Integer score;

    private Boolean notifyViaFeishu;
}
