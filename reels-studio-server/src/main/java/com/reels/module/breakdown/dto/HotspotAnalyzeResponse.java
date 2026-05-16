package com.reels.module.breakdown.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class HotspotAnalyzeResponse {
    private String taskId;
    private String status;
}
