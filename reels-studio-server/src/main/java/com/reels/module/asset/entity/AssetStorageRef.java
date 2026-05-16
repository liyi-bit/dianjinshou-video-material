package com.reels.module.asset.entity;

import lombok.Data;

/**
 * 永久删除素材时用来承载对象存储 key 的轻量 DTO。
 * storage_url 是原片,thumbnail_url 是缩略图,都需要在物理 DELETE 后异步清理。
 */
@Data
public class AssetStorageRef {
    private Long id;
    private String storageUrl;
    private String thumbnailUrl;
}
