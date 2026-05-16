package com.reels.module.asset.upload.dto;

import lombok.Data;

/**
 * 上传时 MD5 查重的查询结果行。
 */
@Data
public class DuplicateAssetRow {
    private Long id;
    private String assetId;
    private String title;
    private String fileName;
    private Long libraryId;
    private Long folderId;
    private String libraryName;
    private String folderPath;
}
