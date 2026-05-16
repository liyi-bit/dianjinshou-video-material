package com.reels.module.asset.upload.controller;

import com.reels.common.Result;
import com.reels.common.tenant.RequirePermission;
import com.reels.module.asset.upload.dto.ChunkUploadResponse;
import com.reels.module.asset.upload.dto.CompleteUploadRequest;
import com.reels.module.asset.upload.dto.CompleteUploadResponse;
import com.reels.module.asset.upload.service.AssetUploadService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/assets/upload")
@RequiredArgsConstructor
public class AssetUploadController {

    private final AssetUploadService uploadService;

    /**
     * POST /api/v1/assets/upload · 分片上传。
     * multipart/form-data 表单字段按 asset-upload.http 契约。
     */
    @PostMapping
    @RequirePermission("asset:upload")
    public Result<ChunkUploadResponse> uploadChunk(
            @RequestParam("file") MultipartFile file,
            @RequestParam("chunkIndex") int chunkIndex,
            @RequestParam("totalChunks") int totalChunks,
            @RequestParam("uploadId") String uploadId,
            @RequestParam("libraryId") Long libraryId) {
        return Result.ok(uploadService.uploadChunk(file, chunkIndex, totalChunks, uploadId, libraryId));
    }

    /**
     * POST /api/v1/assets/upload/complete · 合并 + 入库 + 入队。
     */
    @PostMapping("/complete")
    @RequirePermission("asset:upload")
    public Result<CompleteUploadResponse> complete(@Valid @RequestBody CompleteUploadRequest req) {
        return Result.ok(uploadService.complete(req));
    }
}
