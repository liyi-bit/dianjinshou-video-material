package com.reels.module.folder.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class MoveAssetsRequest {

    @NotEmpty
    private List<Long> assetIds;

    /** null 表示移到素材库根(folder_id = NULL) */
    private Long targetFolderId;

    @NotNull
    private Long libraryId;
}
