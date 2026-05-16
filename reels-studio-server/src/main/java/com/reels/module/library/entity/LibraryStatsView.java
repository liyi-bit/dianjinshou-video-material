package com.reels.module.library.entity;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class LibraryStatsView {
    private Long assetCount;
    private Long totalSize;
    private Long folderCount;
    private OffsetDateTime lastUpdatedAt;
}
