package com.reels.module.asset.upload.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CompleteUploadRequest {
    @NotBlank
    private String uploadId;

    @NotNull
    private Long libraryId;

    private Long folderId;

    @NotNull
    @Min(1)
    private Integer totalChunks;

    @NotBlank
    @Size(max = 500)
    private String fileName;

    @NotNull
    @Min(0)
    private Long fileSize;

    @Size(max = 64)
    private String fileMd5;

    @Size(max = 500)
    private String title;

    @Size(max = 5000)
    private String description;

    /**
     * @deprecated 2026-04-11 调整 4 反转(TASK-M1-019)。
     * 服务端已忽略该字段。无论 true/false/null,上传完成后一律只跑 P0(ffprobe+缩略图+pHash),
     * 用户需在详情面板手动触发 POST /api/v1/assets/{id}/ai-parse 进入 P1/P2 深度解析。
     * 字段保留只为兼容前端老调用体,下一个 M2 周期删除。
     */
    @Deprecated
    private Boolean autoAnalyze;
}
