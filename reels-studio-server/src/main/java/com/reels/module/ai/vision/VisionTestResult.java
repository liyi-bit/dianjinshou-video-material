package com.reels.module.ai.vision;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class VisionTestResult {
    private boolean ok;
    private String message;
    private int latencyMs;
}
