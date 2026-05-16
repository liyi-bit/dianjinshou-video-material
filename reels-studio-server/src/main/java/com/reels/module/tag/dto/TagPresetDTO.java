package com.reels.module.tag.dto;

import com.reels.module.tag.entity.TagPreset;
import lombok.Data;

@Data
public class TagPresetDTO {
    private Long id;
    private String name;
    private String category;
    private String color;
    private int sortOrder;
    private int usageCount;

    public static TagPresetDTO from(TagPreset e) {
        TagPresetDTO dto = new TagPresetDTO();
        dto.setId(e.getId());
        dto.setName(e.getName());
        dto.setCategory(e.getCategory());
        dto.setColor(e.getColor());
        dto.setSortOrder(e.getSortOrder() != null ? e.getSortOrder() : 0);
        dto.setUsageCount(e.getUsageCount() != null ? e.getUsageCount() : 0);
        return dto;
    }
}
