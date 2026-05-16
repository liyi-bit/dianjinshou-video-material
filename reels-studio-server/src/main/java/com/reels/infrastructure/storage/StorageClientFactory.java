package com.reels.infrastructure.storage;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.reels.common.tenant.TenantContext;
import com.reels.config.StorageProperties;
import com.reels.module.settings.dto.StorageConfigDTO;
import com.reels.module.settings.entity.StoragePolicyRow;
import com.reels.module.settings.mapper.StoragePolicyMapper;
import io.minio.MinioClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 存储客户端工厂。
 *
 * <p>根据当前租户（或指定 orgId/wsId）的默认存储策略，返回对应的 StorageClient。
 * 无策略时回落到全局配置（application.yml reels.storage.*）。</p>
 *
 * <p>全局客户端由 {@link com.reels.config.StorageConfig#globalStorageClient} Bean 提供，
 * 根据 {@code reels.storage.active} 选择 MinIO 或 COS。客户端按 policyId 缓存，进程内复用。</p>
 *
 * <p>双向兼容：MinIO 和 COS 均可同时配置。切换 active 后，另一方客户端作为非活跃存储，
 * 在活跃客户端无法识别 URL 时自动兜底读取，实现切换存储后历史数据透明可访问。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StorageClientFactory {

    /** 全局默认存储客户端，由 StorageConfig 根据 reels.storage.active 构建注入。 */
    private final StorageClient globalStorageClient;
    private final StorageProperties globalStorageProps;
    private final StoragePolicyMapper policyMapper;
    private final ObjectMapper objectMapper;

    /**
     * MinIO StorageClient（可选注入）。
     * 仅当 reels.storage.minio.endpoint 配置时存在。
     */
    @Nullable
    @Autowired(required = false)
    @Qualifier("minioStorageClient")
    private StorageClient minioStorageClient;

    /**
     * COS StorageClient（可选注入）。
     * 仅当 reels.storage.cos.bucket 配置时存在。
     */
    @Nullable
    @Autowired(required = false)
    @Qualifier("cosStorageClient")
    private StorageClient cosStorageClient;

    /** policyId → 已构造的 StorageClient，避免每次请求重建连接池。 */
    private final ConcurrentHashMap<Long, StorageClient> cache = new ConcurrentHashMap<>();

    // ------------------------------------------------------------------
    // 公共方法
    // ------------------------------------------------------------------

    /**
     * 获取当前 HTTP 请求租户的默认存储客户端。
     * 依赖 TenantContext 中的 orgId / workspaceId。
     * 无上下文或无策略时回落全局。
     */
    public StorageClient getForCurrentTenant() {
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        if (orgId == null || wsId == null) {
            return getGlobal();
        }
        return getForTenant(orgId, wsId);
    }

    /**
     * 获取指定租户的默认存储客户端。
     * 适用于后台任务（AiTaskWorker / DirectoryWatchService 有明确 orgId/wsId 时）。
     */
    public StorageClient getForTenant(Long orgId, Long wsId) {
        if (orgId == null || wsId == null) return getGlobal();
        try {
            StoragePolicyRow policy = policyMapper.findDefaultForWorkspace(orgId, wsId);
            if (policy == null || policy.getConfigJson() == null) {
                return getGlobal();
            }
            return cache.computeIfAbsent(policy.getId(), id -> buildFromRow(policy));
        } catch (Exception e) {
            log.warn("[storage-factory] failed to resolve policy for org={} ws={}, fallback to global: {}",
                    orgId, wsId, e.getMessage());
            return getGlobal();
        }
    }

    /** 强制使用全局存储客户端（active 存储，application.yml 配置）。 */
    public StorageClient getGlobal() {
        return globalStorageClient;
    }

    /**
     * 返回非活跃存储客户端（可能为 null）。
     *
     * <p>切换存储后，历史数据的 URL 格式属于非活跃存储。
     * AssetMediaFetcher / presignFromPublicUrl 在活跃存储无法识别 URL 时调用此方法兜底。</p>
     *
     * <p>例：active=cos 时返回 minioStorageClient；active=minio 时返回 cosStorageClient。</p>
     */
    @Nullable
    public StorageClient getInactive() {
        String active = globalStorageProps.getActive();
        if ("cos".equalsIgnoreCase(active)) return minioStorageClient;
        return cosStorageClient;
    }

    /**
     * 向后兼容别名，等同于 {@link #getInactive()}。
     * 供旧代码（AssetMediaFetcher）调用，不用批量重命名。
     */
    @Nullable
    public StorageClient getLegacy() {
        return getInactive();
    }

    /**
     * 从 publicUrl 推断使用哪个存储并生成 presigned URL。
     * 优先级：当前租户 client → 全局 client → 非活跃 client → 原样返回。
     */
    public String presignFromPublicUrl(String url, int ttlSeconds) {
        if (url == null || url.isBlank()) return url;

        // 1. 尝试当前租户 client
        try {
            StorageClient tenantClient = getForCurrentTenant();
            String key = tenantClient.extractKey(url);
            if (key != null) {
                return tenantClient.presign(key, ttlSeconds);
            }
        } catch (Exception e) {
            log.warn("[storage-factory] tenant presign failed url={} err={}", url, e.getMessage());
        }

        // 2. 尝试全局（活跃）client
        try {
            StorageClient global = getGlobal();
            String key = global.extractKey(url);
            if (key != null) {
                return global.presign(key, ttlSeconds);
            }
        } catch (Exception e) {
            log.warn("[storage-factory] global presign failed url={} err={}", url, e.getMessage());
        }

        // 3. 尝试非活跃存储（切换存储后，历史 URL 兜底）
        StorageClient inactive = getInactive();
        if (inactive != null) {
            try {
                String key = inactive.extractKey(url);
                if (key != null) {
                    log.debug("[storage-factory] presign via inactive storage url={}", url);
                    return inactive.presign(key, ttlSeconds);
                }
            } catch (Exception e) {
                log.warn("[storage-factory] inactive presign failed url={} err={}", url, e.getMessage());
            }
        }

        log.debug("[storage-factory] presign fallback to raw url={}", url);
        return url;
    }

    /**
     * 将任意格式的存储 URL（含历史旧格式）归一化为当前 publicBaseUrl 格式的直链。
     * 用于缩略图等静态资源——不需要签名，直接通过 nginx 代理访问。
     * 无法识别的 URL（外站直链）原样返回。
     */
    public String rewriteToPublicUrl(String url) {
        if (url == null || url.isBlank()) return url;
        // 1. 尝试当前租户 client
        try {
            StorageClient client = getForCurrentTenant();
            String key = client.extractKey(url);
            if (key != null) return client.publicUrl(key);
        } catch (Exception ignored) {}
        // 2. 尝试全局 client
        try {
            StorageClient global = getGlobal();
            String key = global.extractKey(url);
            if (key != null) return global.publicUrl(key);
        } catch (Exception ignored) {}
        // 3. 原样返回（外站直链）
        return url;
    }

    /** 使缓存中指定策略失效（策略更新/删除后调用）。当前未使用，预留 M3 缓存失效钩子。 */
    public void evict(Long policyId) {
        cache.remove(policyId);
    }

    // ------------------------------------------------------------------
    // 私有构建逻辑
    // ------------------------------------------------------------------

    private StorageClient buildFromRow(StoragePolicyRow row) {
        StorageConfigDTO cfg;
        try {
            cfg = objectMapper.readValue(row.getConfigJson(), StorageConfigDTO.class);
        } catch (Exception e) {
            log.error("[storage-factory] failed to parse config for policy {}: {}", row.getId(), e.getMessage());
            return getGlobal();
        }

        String type = row.getType();
        if ("cos".equalsIgnoreCase(type)) {
            if (isEmpty(cfg.getAccessKey()) || isEmpty(cfg.getSecretKey())
                    || isEmpty(cfg.getBucket()) || isEmpty(cfg.getRegion())) {
                log.warn("[storage-factory] COS policy {} missing required fields, fallback to global", row.getId());
                return getGlobal();
            }
            log.info("[storage-factory] building CosStorageClient policyId={} bucket={} region={}",
                    row.getId(), cfg.getBucket(), cfg.getRegion());
            return new CosStorageClient(cfg.getAccessKey(), cfg.getSecretKey(),
                    cfg.getBucket(), cfg.getRegion());
        } else {
            // minio 或未知类型，走 MinIO SDK
            if (isEmpty(cfg.getEndpoint()) || isEmpty(cfg.getBucket())) {
                log.warn("[storage-factory] MinIO policy {} missing endpoint/bucket, fallback to global", row.getId());
                return getGlobal();
            }
            if (isEmpty(cfg.getAccessKey()) || isEmpty(cfg.getSecretKey())) {
                log.warn("[storage-factory] MinIO policy {} missing credentials, fallback to global", row.getId());
                return getGlobal();
            }
            log.info("[storage-factory] building MinioStorageClient policyId={} endpoint={} bucket={}",
                    row.getId(), cfg.getEndpoint(), cfg.getBucket());
            MinioClient mc = MinioClient.builder()
                    .endpoint(cfg.getEndpoint())
                    .credentials(cfg.getAccessKey(), cfg.getSecretKey())
                    .build();
            return new MinioStorageClient(mc, cfg.getBucket(), cfg.getEndpoint(), null);
        }
    }

    private static boolean isEmpty(String s) {
        return s == null || s.isBlank();
    }
}
