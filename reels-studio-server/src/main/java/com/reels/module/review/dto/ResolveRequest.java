package com.reels.module.review.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ResolveRequest {
    @NotNull(message = "resolved required")
    private Boolean resolved;
}
