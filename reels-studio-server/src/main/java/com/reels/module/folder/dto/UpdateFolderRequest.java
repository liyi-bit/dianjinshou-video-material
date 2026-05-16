package com.reels.module.folder.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateFolderRequest {
    @Size(max = 200)
    private String name;

    /** 移动到新父文件夹;传 null 不改;传 0 表示移到顶层(null) */
    private Long parentId;

    private Integer sortOrder;
}
