package com.reels.module.asset.dto;

import lombok.Data;

/**
 * 快捷筛选各项的计数。由一条 FILTER 聚合 SQL 一次性获取。
 */
@Data
public class FilterCountsDTO {
    private long all;
    private long untagged;
    private long pendingReview;
    private long reviewed;
    private long highlight;
    private long recent;
    private long trash;
}
