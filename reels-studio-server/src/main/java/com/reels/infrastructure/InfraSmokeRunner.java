package com.reels.infrastructure;

import com.reels.config.StorageProperties;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

/**
 * One-shot infra smoke check at startup (local profile only).
 * Verifies PG + Redis + MinIO round-trip so TASK-000 acceptance can be proved.
 */
@Slf4j
@Component
@Profile("local")
@RequiredArgsConstructor
public class InfraSmokeRunner implements CommandLineRunner {

    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;
    private final StorageProperties storage;

    /** MinIO 可选注入：type=cos 时 Bean 不存在，跳过 MinIO smoke test。 */
    @Nullable
    @Autowired(required = false)
    private MinioClient minio;

    @Override
    public void run(String... args) throws Exception {
        log.info("========== INFRA SMOKE CHECK START ==========");

        // 1. PostgreSQL
        Integer pgOne = jdbc.queryForObject("SELECT 1", Integer.class);
        String pgVersion = jdbc.queryForObject("SELECT version()", String.class);
        log.info("[PG] SELECT 1 = {}", pgOne);
        log.info("[PG] version: {}", pgVersion);

        // pgvector check (non-fatal)
        try {
            String ext = jdbc.queryForObject(
                "SELECT extname FROM pg_extension WHERE extname='vector'", String.class);
            log.info("[PG] pgvector extension: {}", ext != null ? "INSTALLED" : "NOT INSTALLED (M3 will need it)");
        } catch (Exception e) {
            log.warn("[PG] pgvector check failed: {}", e.getMessage());
        }

        // 2. Redis
        String redisKey = "reels:smoke:" + System.currentTimeMillis();
        redis.opsForValue().set(redisKey, "pong");
        String redisVal = redis.opsForValue().get(redisKey);
        redis.delete(redisKey);
        log.info("[Redis] SET/GET round-trip: {}", redisVal);
        if (!"pong".equals(redisVal)) {
            throw new IllegalStateException("Redis smoke failed: expected 'pong', got " + redisVal);
        }

        // 3. MinIO: bucket exists -> put 1 byte -> get -> verify -> delete
        if (minio == null) {
            log.info("[MinIO] skipped (storage type = {})", storage.getType());
        } else {
            String bucket = storage.getBucket();
            boolean exists = minio.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
            if (!exists) {
                log.warn("[MinIO] bucket '{}' missing, creating...", bucket);
                minio.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
            String objectKey = "smoke/" + System.currentTimeMillis() + ".bin";
            byte[] payload = new byte[]{42};
            minio.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .stream(new ByteArrayInputStream(payload), payload.length, -1)
                    .contentType("application/octet-stream")
                    .build());
            try (InputStream in = minio.getObject(GetObjectArgs.builder()
                    .bucket(bucket).object(objectKey).build())) {
                byte[] read = in.readAllBytes();
                if (read.length != 1 || read[0] != 42) {
                    throw new IllegalStateException("MinIO round-trip mismatch");
                }
            }
            minio.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(objectKey).build());
            log.info("[MinIO] bucket='{}' put/get/delete 1-byte object OK", bucket);
        }

        // 4. Schema verification (TASK-M1-001)
        log.info("---------- SCHEMA CHECK (TASK-M1-001) ----------");
        String[] tables = {"organization", "workspace", "user_account",
                "user_workspace_role", "role_permission"};
        for (String t : tables) {
            Long count = jdbc.queryForObject("SELECT COUNT(*) FROM " + t, Long.class);
            log.info("[Schema] {}: {} rows", t, count);
        }
        Long rpCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM role_permission", Long.class);
        if (rpCount == null || rpCount != 44) {
            throw new IllegalStateException(
                    "Expected 44 role_permission rows (org_admin=23, creator=12, reviewer=9), got " + rpCount);
        }
        String adminEmail = jdbc.queryForObject(
                "SELECT email FROM user_account WHERE is_super_admin=true LIMIT 1", String.class);
        log.info("[Schema] super admin: {}", adminEmail);

        // V3 · 跨租户测试种子(admin + creator,两个独立的 org/workspace)
        Long userCount = jdbc.queryForObject("SELECT COUNT(*) FROM user_account", Long.class);
        Long orgCount = jdbc.queryForObject("SELECT COUNT(*) FROM organization", Long.class);
        if (userCount != null && userCount >= 2 && orgCount != null && orgCount >= 2) {
            log.info("[Schema] cross-tenant seed (V3): {} users, {} orgs", userCount, orgCount);
        }

        log.info("========== INFRA SMOKE CHECK PASSED ==========");
    }
}
