package com.reels.module.dashboard.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class TrendQuery {

    @NotBlank
    @Pattern(regexp = "asset\\.added|ai\\.analyzed|storage\\.bytes",
             message = "metric 必须是 asset.added | ai.analyzed | storage.bytes")
    private String metric;

    @NotBlank
    @Pattern(regexp = "7d|30d|90d",
             message = "range 必须是 7d | 30d | 90d")
    private String range;

    @Pattern(regexp = "workspace|org")
    private String scope = "workspace";
}
