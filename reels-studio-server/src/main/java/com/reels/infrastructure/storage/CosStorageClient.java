package com.reels.infrastructure.storage;

import com.qcloud.cos.COSClient;
import com.qcloud.cos.ClientConfig;
import com.qcloud.cos.auth.BasicCOSCredentials;
import com.qcloud.cos.auth.COSCredentials;
import com.qcloud.cos.exception.CosServiceException;
import com.qcloud.cos.http.HttpMethodName;
import com.qcloud.cos.model.COSObject;
import com.qcloud.cos.model.DeleteObjectRequest;
import com.qcloud.cos.model.GeneratePresignedUrlRequest;
import com.qcloud.cos.model.ObjectMetadata;
import com.qcloud.cos.model.PutObjectRequest;
import com.qcloud.cos.region.Region;
import lombok.extern.slf4j.Slf4j;

import java.io.InputStream;
import java.net.URL;
import java.util.Date;
import java.util.List;

/**
 * 腾讯云 COS 存储实现。
 *
 * <p>COS 使用 region 自动推导 endpoint,不需要手动填 endpoint 字段。</p>
 * <p>公网 URL 格式:{@code https://{bucket}.cos.{region}.myqcloud.com/{key}}</p>
 * <p>chunk compose 不支持,返回 false 触发调用方的 streamConcat 回落路径。</p>
 */
@Slf4j
public class CosStorageClient implements StorageClient {

    private final COSClient client;
    private final String bucket;
    private final String region;

    public CosStorageClient(String secretId, String secretKey, String bucket, String region) {
        COSCredentials cred = new BasicCOSCredentials(secretId, secretKey);
        ClientConfig config = new ClientConfig(new Region(region));
        this.client = new COSClient(cred, config);
        this.bucket = bucket;
        this.region = region;
    }

    @Override
    public String getType() { return "cos"; }

    @Override
    public void put(String key, InputStream stream, long size, String contentType) throws Exception {
        ObjectMetadata meta = new ObjectMetadata();
        if (size >= 0) meta.setContentLength(size);
        if (contentType != null) meta.setContentType(contentType);
        PutObjectRequest req = new PutObjectRequest(bucket, key, stream, meta);
        client.putObject(req);
    }

    @Override
    public long statSize(String key) throws Exception {
        try {
            return client.getObjectMetadata(bucket, key).getContentLength();
        } catch (CosServiceException e) {
            if (e.getStatusCode() == 404 || "NoSuchKey".equals(e.getErrorCode())) {
                throw new StorageObjectNotFoundException(key);
            }
            throw e;
        }
    }

    @Override
    public InputStream get(String key) throws Exception {
        COSObject obj = client.getObject(bucket, key);
        return obj.getObjectContent();
    }

    /** COS 不支持 composeObject;返回 false,调用方走 streamConcat。 */
    @Override
    public boolean tryCompose(List<String> sourceKeys, String destKey) throws Exception {
        return false;
    }

    @Override
    public void delete(String key) throws Exception {
        try {
            client.deleteObject(new DeleteObjectRequest(bucket, key));
        } catch (Exception e) {
            log.warn("[cos] delete failed key={} err={}", key, e.getMessage());
        }
    }

    @Override
    public String presign(String key, int ttlSeconds) throws Exception {
        Date expiration = new Date(System.currentTimeMillis() + (long) ttlSeconds * 1000L);
        GeneratePresignedUrlRequest req = new GeneratePresignedUrlRequest(bucket, key, HttpMethodName.GET);
        req.setExpiration(expiration);
        URL url = client.generatePresignedUrl(req);
        return url.toString();
    }

    /** 标准 COS 公网 URL:https://{bucket}.cos.{region}.myqcloud.com/{key} */
    @Override
    public String publicUrl(String key) {
        return "https://" + bucket + ".cos." + region + ".myqcloud.com/" + key;
    }

    @Override
    public String extractKey(String publicUrl) {
        if (publicUrl == null) return null;
        String prefix = "https://" + bucket + ".cos." + region + ".myqcloud.com/";
        if (publicUrl.startsWith(prefix)) return publicUrl.substring(prefix.length());
        // 去掉 query string 的签名参数再比较
        String bare = publicUrl.contains("?") ? publicUrl.substring(0, publicUrl.indexOf('?')) : publicUrl;
        if (bare.startsWith(prefix)) return bare.substring(prefix.length());
        return null;
    }
}
