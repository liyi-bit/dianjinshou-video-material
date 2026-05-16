package com.reels.config;

import com.reels.infrastructure.storage.CosStorageClient;
import com.reels.infrastructure.storage.MinioStorageClient;
import com.reels.infrastructure.storage.StorageClient;
import io.minio.MinioClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.lang.Nullable;

@Configuration
public class StorageConfig {

    /**
     * MinIO SDK Bean（可选）。
     * 仅当 reels.storage.minio.endpoint 非空时创建；
     * 供 InfraSmokeRunner smoke test 直接使用。
     */
    @Bean
    @Nullable
    public MinioClient minioClient(StorageProperties props) {
        StorageProperties.MinioConfig cfg = props.getMinio();
        if (cfg == null || cfg.getEndpoint() == null || cfg.getEndpoint().isBlank()) return null;
        return MinioClient.builder()
                .endpoint(cfg.getEndpoint())
                .credentials(cfg.getAccessKey(), cfg.getSecretKey())
                .build();
    }

    /**
     * MinIO StorageClient Bean（可选，Bean 名 "minioStorageClient"）。
     * 仅当 reels.storage.minio.endpoint 非空时创建。
     * 供 StorageClientFactory 作为非活跃存储兜底，或 active=minio 时作为主存储。
     */
    @Bean("minioStorageClient")
    @Nullable
    public StorageClient minioStorageClient(StorageProperties props) {
        StorageProperties.MinioConfig cfg = props.getMinio();
        if (cfg == null || cfg.getEndpoint() == null || cfg.getEndpoint().isBlank()) return null;
        MinioClient mc = MinioClient.builder()
                .endpoint(cfg.getEndpoint())
                .credentials(cfg.getAccessKey(), cfg.getSecretKey())
                .build();
        return new MinioStorageClient(mc, cfg.getBucket(), cfg.getEndpoint(), cfg.getPublicBaseUrl());
    }

    /**
     * COS StorageClient Bean（可选，Bean 名 "cosStorageClient"）。
     * 仅当 reels.storage.cos.bucket 非空时创建。
     * 供 StorageClientFactory 作为非活跃存储兜底，或 active=cos 时作为主存储。
     */
    @Bean("cosStorageClient")
    @Nullable
    public StorageClient cosStorageClient(StorageProperties props) {
        StorageProperties.CosConfig cfg = props.getCos();
        if (cfg == null || cfg.getBucket() == null || cfg.getBucket().isBlank()) return null;
        return new CosStorageClient(cfg.getAccessKey(), cfg.getSecretKey(),
                cfg.getBucket(), cfg.getRegion());
    }

    /**
     * 全局默认 StorageClient（@Primary），根据 reels.storage.active 返回活跃存储客户端。
     *
     * <p>StorageClientFactory 注入此 Bean 作为写入目标与主读取回退客户端。
     * 切换 active 后重启即可无缝迁移，另一方 Bean 仍保留供历史 URL 兜底读取。</p>
     */
    @Bean
    @Primary
    public StorageClient globalStorageClient(StorageProperties props) {
        String active = props.getActive() == null ? "minio" : props.getActive().toLowerCase();
        if ("cos".equals(active)) {
            StorageProperties.CosConfig cos = props.getCos();
            if (cos == null || cos.getBucket() == null || cos.getBucket().isBlank()) {
                throw new IllegalStateException(
                        "[storage] active=cos 但 reels.storage.cos.bucket 未配置");
            }
            return new CosStorageClient(cos.getAccessKey(), cos.getSecretKey(),
                    cos.getBucket(), cos.getRegion());
        }
        // minio（默认）
        StorageProperties.MinioConfig minio = props.getMinio();
        if (minio == null || minio.getEndpoint() == null || minio.getEndpoint().isBlank()) {
            throw new IllegalStateException(
                    "[storage] active=minio 但 reels.storage.minio.endpoint 未配置");
        }
        MinioClient mc = MinioClient.builder()
                .endpoint(minio.getEndpoint())
                .credentials(minio.getAccessKey(), minio.getSecretKey())
                .build();
        return new MinioStorageClient(mc, minio.getBucket(), minio.getEndpoint(), minio.getPublicBaseUrl());
    }
}
