package com.reels.module.folder.entity;

import lombok.Data;

@Data
public class FolderTreeView {
    private Long id;
    private String folderId;
    private Long parentId;
    private String name;
    private String path;
    private Integer sortOrder;
    private Long assetCount;
}
