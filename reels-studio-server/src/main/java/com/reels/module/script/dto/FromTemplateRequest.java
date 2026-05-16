package com.reels.module.script.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class FromTemplateRequest {

    @NotBlank
    @Size(max = 50)
    private String templateKey;

    @NotBlank
    @Size(max = 500)
    private String title;

    @Size(max = 50)
    private String category;
}
