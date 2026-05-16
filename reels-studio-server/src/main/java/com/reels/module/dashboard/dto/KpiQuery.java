package com.reels.module.dashboard.dto;

import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class KpiQuery {

    @Pattern(regexp = "workspace|org", message = "scope 必须是 workspace 或 org")
    private String scope = "workspace";
}
