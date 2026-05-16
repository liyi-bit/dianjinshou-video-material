package com.reels.module.folder.dto;

import com.reels.module.folder.entity.Folder;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class FolderDTO {
    private Long id;
    private String folderId;
    private Long libraryId;
    private Long parentId;
    private String name;
    private String path;
    private Integer sortOrder;
    private OffsetDateTime createdAt;

    public static FolderDTO from(Folder e) {
        FolderDTO d = new FolderDTO();
        d.id = e.getId();
        d.folderId = e.getFolderId();
        d.libraryId = e.getLibraryId();
        d.parentId = e.getParentId();
        d.name = e.getName();
        d.path = e.getPath();
        d.sortOrder = e.getSortOrder();
        d.createdAt = e.getCreatedAt();
        return d;
    }
}
