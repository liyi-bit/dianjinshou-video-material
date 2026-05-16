package com.reels.module.review.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class AddCommentRequest {
    private Long parentCommentId;

    private Integer shotIndex;

    private BigDecimal timestampSeconds;

    @NotBlank(message = "severity required")
    @Pattern(regexp = "critical|suggestion|positive", message = "severity 非法")
    private String severity;

    @NotNull(message = "content required")
    @Size(min = 1, max = 5000, message = "content 长度 1-5000")
    private String content;

    private List<Long> mentionedUserIds;
}
