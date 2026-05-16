package com.reels.infrastructure.storage;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/**
 * 对象存储统一接口。
 *
 * <p>M1 实现:MinioStorageClient(全局默认) + CosStorageClient(腾讯云 COS)。</p>
 * <p>M3 扩展:OSS / S3 直接 implements 本接口,pipeline 零改动。</p>
 */
public interface StorageClient {

    /** 存储类型标识:"minio" / "cos" */
    String getType();

    /** 上传对象流。size < 0 表示未知大小(部分实现不支持,应尽量传真实 size)。 */
    void put(String key, InputStream stream, long size, String contentType) throws Exception;

    /**
     * 返回对象大小(字节)。
     *
     * @throws StorageObjectNotFoundException 对象不存在
     */
    long statSize(String key) throws Exception;

    /** 下载对象流。调用方负责关闭流。 */
    InputStream get(String key) throws Exception;

    /**
     * 尝试服务端 compose 合并(MinIO/S3 composeObject)。
     *
     * @return true = 已 compose 成功;false = 不支持,调用方回落到 streamConcat
     */
    boolean tryCompose(List<String> sourceKeys, String destKey) throws Exception;

    /** 删除对象(静默失败:对象不存在时不应抛出异常)。 */
    void delete(String key) throws Exception;

    /**
     * 生成临时可访问的签名 URL。
     *
     * @param ttlSeconds 有效期(秒)
     */
    String presign(String key, int ttlSeconds) throws Exception;

    /**
     * 构造对象的"落库" URL(存入 asset.storage_url / thumbnail_url 等)。
     * 不保证公网可直接访问——用 presign() 拿可访问 URL。
     */
    String publicUrl(String key);

    /**
     * 从 publicUrl 中提取 objectKey。
     *
     * @return key,或 null(URL 不属于本存储实例)
     */
    String extractKey(String publicUrl);

    /** 默认实现:用 get(key) 流式写入本地文件。MinioStorageClient 可 Override 为 downloadObject 加速。 */
    default void downloadToFile(String key, Path destFile) throws Exception {
        Files.createDirectories(destFile.getParent());
        try (InputStream in = get(key)) {
            Files.copy(in, destFile, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
