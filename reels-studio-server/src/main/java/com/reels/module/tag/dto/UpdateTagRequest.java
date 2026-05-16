package com.reels.module.tag.dto;

import lombok.Data;

@Data
public class UpdateTagRequest {
    private String name;
    private String category;
    private String color;
    private Integer sortOrder;
}
