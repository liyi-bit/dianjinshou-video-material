package com.reels.infrastructure.storage;

import io.minio.ComposeObjectArgs;
import io.minio.ComposeSource;
import io.minio.DownloadObjectArgs;
import io.minio.GetObjectArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.errors.ErrorResponseException;
import io.minio.http.Method;
import lombok.extern.slf4j.Slf4j;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * MinIO / S3 兼容存储实现。
 * 每个实例对应一套配置(endpoint + bucket + 凭证),由 StorageClientFactory 构造。
 */
@Slf4j
public class MinioStorageClient implements StorageClient {

    private final MinioClient client;
    private final String bucket;
    private final String endpoint;     // 用于构造公网 URL
    private final String publicBaseUrl; // 自定义域名(可 null)

    public MinioStorageClient(MinioClient client, String bucket, String endpoint, String publicBaseUrl) {
        this.client = client;
        this.bucket = bucket;
        this.endpoint = endpoint;
        this.publicBaseUrl = publicBaseUrl;
    }

    @Override
    public String getType() { return "minio"; }

    @Override
    public void put(String key, InputStream stream, long size, String contentType) throws Exception {
        client.putObject(PutObjectArgs.builder()
                .bucket(bucket)
                .object(key)
                .stream(stream, size, -1)
                .contentType(contentType != null ? contentType : "application/octet-stream")
                .build());
    }

    @Override
    public long statSize(String key) throws Exception {
        try {
            return client.statObject(StatObjectArgs.builder()
                    .bucket(bucket).object(key).build()).size();
        } catch (ErrorResponseException e) {
            if ("NoSuchKey".equals(e.errorResponse().code())) {
                throw new StorageObjectNotFoundException(key);
            }
            throw e;
        }
    }

    @Override
    public InputStream get(String key) throws Exception {
        return client.getObject(GetObjectArgs.builder()
                .bucket(bucket).object(key).build());
    }

    @Override
    public boolean tryCompose(List<String> sourceKeys, String destKey) throws Exception {
        List<ComposeSource> sources = sourceKeys.stream()
                .map(k -> ComposeSource.builder().bucket(bucket).object(k).build())
                .toList();
        client.composeObject(ComposeObjectArgs.builder()
                .bucket(bucket)
                .object(destKey)
                .sources(sources)
                .build());
        return true;
    }

    @Override
    public void delete(String key) throws Exception {
        try {
            client.removeObject(RemoveObjectArgs.builder()
                    .bucket(bucket).object(key).build());
        } catch (Exception e) {
            log.warn("[minio] delete failed key={} err={}", key, e.getMessage());
        }
    }

    @Override
    public String presign(String key, int ttlSeconds) throws Exception {
        String url = client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                .method(Method.GET)
                .bucket(bucket)
                .object(key)
                .expiry(ttlSeconds, TimeUnit.SECONDS)
                .build());
        // 将内网 endpoint（如 http://host.docker.internal:9000/bucket）
        // 替换为 publicBaseUrl（如 http://domain.com/minio/bucket），
        // 使浏览器可直接访问。nginx 代理时需透传 Host: host.docker.internal:9000
        // 以保证 MinIO 签名校验通过。
        if (publicBaseUrl != null && !publicBaseUrl.isBlank()) {
            String internalPrefix = (endpoint.endsWith("/") ? endpoint : endpoint + "/") + bucket;
            String publicPrefix = publicBaseUrl.endsWith("/")
                    ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1)
                    : publicBaseUrl;
            if (url.startsWith(internalPrefix)) {
                url = publicPrefix + url.substring(internalPrefix.length());
            }
        }
        return url;
    }

    @Override
    public String publicUrl(String key) {
        if (publicBaseUrl != null && !publicBaseUrl.isBlank()) {
            String base = publicBaseUrl.endsWith("/") ? publicBaseUrl : publicBaseUrl + "/";
            return base + key;
        }
        String ep = endpoint.endsWith("/") ? endpoint : endpoint + "/";
        return ep + bucket + "/" + key;
    }

    @Override
    public String extractKey(String publicUrl) {
        if (publicUrl == null) return null;
        // 1. 优先匹配 publicBaseUrl 前缀（最精确）
        if (publicBaseUrl != null && !publicBaseUrl.isBlank()) {
            String prefix = publicBaseUrl.endsWith("/") ? publicBaseUrl : publicBaseUrl + "/";
            if (publicUrl.startsWith(prefix)) return publicUrl.substring(prefix.length());
        }
        // 2. 匹配 endpoint + bucket 前缀（内网直链）
        String ep = endpoint.endsWith("/") ? endpoint : endpoint + "/";
        String epPrefix = ep + bucket + "/";
        if (publicUrl.startsWith(epPrefix)) return publicUrl.substring(epPrefix.length());
        // 3. 路径兜底：只要 URL 中含 /{bucket}/ 就提取后续部分作为 key。
        //    用于历史 URL 的 host/port 已变更（如 :9000 → nginx 代理）的兼容场景。
        String bucketPath = "/" + bucket + "/";
        int idx = publicUrl.indexOf(bucketPath);
        if (idx >= 0) {
            String keyWithQuery = publicUrl.substring(idx + bucketPath.length());
            return keyWithQuery.split("\\?")[0]; // 去掉 presigned URL 的查询参数
        }
        return null;
    }

    /** Override:用 MinIO downloadObject 直写文件,避免中间流缓冲。 */
    @Override
    public void downloadToFile(String key, Path destFile) throws Exception {
        Files.createDirectories(destFile.getParent());
        if (Files.exists(destFile)) Files.delete(destFile);
        client.downloadObject(DownloadObjectArgs.builder()
                .bucket(bucket)
                .object(key)
                .filename(destFile.toString())
                .build());
    }
}
