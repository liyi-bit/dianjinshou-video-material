package com.reels.module.folder.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateFolderRequest {
    @NotNull
    private Long libraryId;

    /** null = 顶层 */
    private Long parentId;

    @NotBlank
    @Size(max = 200)
    private String name;
}
