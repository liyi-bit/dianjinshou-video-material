package com.reels.module.library.dto;

import com.reels.module.library.entity.LibraryStatsView;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class LibraryStatsDTO {
    private long assetCount;
    private long totalSize;
    private long folderCount;
    private OffsetDateTime lastUpdatedAt;

    public static LibraryStatsDTO from(LibraryStatsView v) {
        LibraryStatsDTO d = new LibraryStatsDTO();
        d.assetCount = v.getAssetCount() == null ? 0 : v.getAssetCount();
        d.totalSize = v.getTotalSize() == null ? 0 : v.getTotalSize();
        d.folderCount = v.getFolderCount() == null ? 0 : v.getFolderCount();
        d.lastUpdatedAt = v.getLastUpdatedAt();
        return d;
    }
}
