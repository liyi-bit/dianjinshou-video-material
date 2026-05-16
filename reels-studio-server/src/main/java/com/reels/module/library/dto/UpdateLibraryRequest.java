package com.reels.module.library.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateLibraryRequest {
    @Size(max = 200)
    private String name;

    @Size(max = 5000)
    private String description;

    private Long teamGroupId;

    private String accessType;
}
