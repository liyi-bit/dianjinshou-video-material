package com.reels.module.library.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateLibraryRequest {
    @NotBlank
    @Size(max = 200)
    private String name;

    @Size(max = 5000)
    private String description;

    private Long teamGroupId;

    /** team / group / private,null 时默认 team */
    private String accessType;
}
