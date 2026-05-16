package com.reels.infrastructure.storage;

import com.reels.config.StorageProperties;
import io.minio.MinioClient;
import io.minio.SetBucketPolicyArgs;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

/**
 * 应用启动时把 MinIO bucket 设为匿名只读。
 *
 * <p>插件采集的视频/封面经 nginx 反代时 Host 会被改写，导致 presign 签名校验
 * 失败（403）。统一把 bucket 设为 public-read 后，资源走直链永不过期，
 * 也不再有 Host 一致性问题。</p>
 *
 * <p>仅对 active=minio 生效；COS 有自己的 bucket ACL，不在这里处理。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MinioBucketPolicyInit {

    private final StorageProperties props;

    @Nullable
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @Qualifier("minioClient")
    private MinioClient minioClient;

    @PostConstruct
    public void applyPublicReadPolicy() {
        if (minioClient == null) return;
        StorageProperties.MinioConfig cfg = props.getMinio();
        if (cfg == null || cfg.getBucket() == null || cfg.getBucket().isBlank()) return;

        String bucket = cfg.getBucket();
        String policy = "{"
                + "\"Version\":\"2012-10-17\","
                + "\"Statement\":[{"
                + "\"Effect\":\"Allow\","
                + "\"Principal\":{\"AWS\":[\"*\"]},"
                + "\"Action\":[\"s3:GetObject\"],"
                + "\"Resource\":[\"arn:aws:s3:::" + bucket + "/*\"]"
                + "}]"
                + "}";
        try {
            minioClient.setBucketPolicy(SetBucketPolicyArgs.builder()
                    .bucket(bucket)
                    .config(policy)
                    .build());
            log.info("[minio-policy] bucket={} set to public-read (anonymous GetObject)", bucket);
        } catch (Exception e) {
            log.warn("[minio-policy] failed to set public-read policy on bucket={}: {}",
                    bucket, e.getMessage());
        }
    }
}
