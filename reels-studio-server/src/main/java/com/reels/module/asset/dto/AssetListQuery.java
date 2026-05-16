package com.reels.module.asset.dto;

import lombok.Data;

@Data
public class AssetListQuery {
    private Long libraryId;
    private Long folderId;
    private Integer page;
    private Integer size;
    private String sort;        // "createdAt:desc" / "rating:desc" / ...
    private String tags;        // "a,b,c"
    private java.math.BigDecimal ratingMin;
    /** 快捷筛选:all | untagged | pending_review | reviewed | highlight | recent | trash */
    private String quickFilter;
    /** 关键词（标题/描述 ILIKE） */
    private String keyword;
    /** 仅前端提示,后端不用:grid / list / waterfall */
    private String view;
}
