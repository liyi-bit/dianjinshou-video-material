package com.reels.module.breakdown.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class HotspotCommentRequest {
    @NotBlank
    @Size(max = 2000)
    private String content;

    /** 可选:父评论 commentId,用于回复 */
    private String parentId;

    /** 可选:@ 的 user_id 列表,本版仅存储不渲染 */
    private Long[] mentions;
}
