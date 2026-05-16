package com.reels.module.asset.upload.controller;

import com.reels.common.Result;
import com.reels.common.tenant.RequirePermission;
import com.reels.module.asset.upload.dto.UrlImportRequest;
import com.reels.module.asset.upload.dto.UrlImportResponse;
import com.reels.module.asset.upload.service.AssetUploadService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 采集入口(TASK-M1-008 含 URL 导入;M1-Sprint3 加入浏览器插件回传 / 监控目录)。
 * URL 导入是 A1 兜底,永远不能被其它采集方式替代。
 */
@RestController
@RequestMapping("/api/v1/capture")
@RequiredArgsConstructor
public class CaptureController {

    private final AssetUploadService uploadService;

    @PostMapping("/url-import")
    @RequirePermission("asset:capture")
    public Result<UrlImportResponse> urlImport(@Valid @RequestBody UrlImportRequest req) {
        return Result.ok(uploadService.importFromUrl(req));
    }
}
