package com.reels.module.library.dto;

import com.reels.module.library.entity.Library;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class LibraryDTO {
    private Long id;
    private String libraryId;
    private String name;
    private String description;
    private Long teamGroupId;
    private String accessType;
    private CreatedBy createdBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    @Data
    public static class CreatedBy {
        private Long id;
        private String name;
    }

    public static LibraryDTO from(Library e) {
        LibraryDTO d = new LibraryDTO();
        d.id = e.getId();
        d.libraryId = e.getLibraryId();
        d.name = e.getName();
        d.description = e.getDescription();
        d.teamGroupId = e.getTeamGroupId();
        d.accessType = e.getAccessType();
        CreatedBy cb = new CreatedBy();
        cb.setId(e.getCreatedBy());
        cb.setName(e.getCreatorName());
        d.createdBy = cb;
        d.createdAt = e.getCreatedAt();
        d.updatedAt = e.getUpdatedAt();
        return d;
    }
}
