package com.reels.module.breakdown.dto;

import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;

@Data
public class HotspotCommentVo {
    private String commentId;
    private String hotspotId;
    private String parentId;
    private String content;
    private List<Long> mentions;
    private Long createdBy;
    private String createdByName;
    private String createdByAvatar;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
