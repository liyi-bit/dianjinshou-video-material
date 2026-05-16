package com.reels.module.asset.upload.dto;

import lombok.Data;

@Data
public class UrlImportResponse {
    private String assetId;
    private Long id;
    private String status;
    private String sourceUrl;
    private String analyzeTaskId;
}
