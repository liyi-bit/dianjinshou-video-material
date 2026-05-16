package com.reels.module.asset.upload.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ChunkUploadResponse {
    private String uploadId;
    private int chunkIndex;
    private boolean received;
}
