package com.reels.module.asset.upload.dto;

import lombok.Data;

@Data
public class CompleteUploadResponse {
    private String assetId;
    private Long id;
    private String fileName;
    private Long fileSize;
    private String status;        // "uploaded" | "pending"
    private String analyzeTaskId; // ai_parse_task.task_id
    private DuplicateInfo duplicate;

    @Data
    public static class DuplicateInfo {
        private String assetId;
        private Long id;
        private String title;
        private String libraryName;
        private String folderPath;
        private String fileName;
    }
}
