package com.reels.module.folder.dto;

import com.reels.module.folder.entity.FolderTreeView;
import lombok.Data;

@Data
public class FolderTreeNodeDTO {
    private Long id;
    private String folderId;
    private Long parentId;
    private String name;
    private String path;
    private Integer sortOrder;
    private long assetCount;

    public static FolderTreeNodeDTO from(FolderTreeView v) {
        FolderTreeNodeDTO d = new FolderTreeNodeDTO();
        d.id = v.getId();
        d.folderId = v.getFolderId();
        d.parentId = v.getParentId();
        d.name = v.getName();
        d.path = v.getPath();
        d.sortOrder = v.getSortOrder();
        d.assetCount = v.getAssetCount() == null ? 0 : v.getAssetCount();
        return d;
    }
}
