package com.reels.module.review.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class EditCommentRequest {
    @NotBlank(message = "content required")
    @Size(min = 1, max = 5000)
    private String content;

    @Pattern(regexp = "critical|suggestion|positive", message = "severity 非法")
    private String severity;

    private List<Long> mentionedUserIds;
}
