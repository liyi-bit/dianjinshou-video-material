package com.reels.infrastructure.storage;

/** 对象不存在时由 StorageClient 实现类抛出,调用方用于区分"不存在"与其他存储错误。 */
public class StorageObjectNotFoundException extends RuntimeException {
    public StorageObjectNotFoundException(String key) {
        super("Storage object not found: " + key);
    }
}
