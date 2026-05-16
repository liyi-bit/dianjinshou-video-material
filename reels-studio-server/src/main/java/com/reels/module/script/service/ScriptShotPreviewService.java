package com.reels.module.script.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.reels.common.ErrorCode;
import com.reels.common.tenant.TenantContext;
import com.reels.config.AiInfraProperties;
import com.reels.infrastructure.ffmpeg.FFmpegService;
import com.reels.infrastructure.storage.StorageClient;
import com.reels.infrastructure.storage.StorageClientFactory;
import com.reels.module.ai.AssetMediaFetcher;
import com.reels.module.asset.entity.Asset;
import com.reels.module.asset.mapper.AssetMapper;
import com.reels.module.asset.mapper.AssetWriteMapper;
import com.reels.module.script.entity.ScriptRow;
import com.reels.module.script.mapper.ScriptMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/**
 * V43 · 脚本分镜预览帧:上传 / 从关联素材抽帧 / 删除。
 *
 * 设计要点:
 *   · shot_previews 是 script 主表上的 JSONB 列,格式 {shotIndex(string): previewUrl(string)}
 *   · 三个端点只改这一列,不动 shots_json;版本快照不保留预览帧
 *   · 自动抽帧取 shot.assetRefs[0] 的 range 起点;若 range 为空或不合法,从 0 秒抽
 *   · 越权 / 不存在的 script 统一 404 (SCRIPT_NOT_FOUND) · 跨租户不透露存在性
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScriptShotPreviewService {

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/jpg", "image/png", "image/webp"
    );
    private static final long MAX_SIZE_BYTES = 5L * 1024 * 1024;

    private final ScriptMapper scriptMapper;
    private final ObjectMapper objectMapper;
    private final StorageClientFactory storageFactory;
    private final FFmpegService ffmpegService;
    private final AssetMediaFetcher mediaFetcher;
    private final AssetMapper assetMapper;
    private final AssetWriteMapper assetWriteMapper;
    private final AiInfraProperties aiInfraProperties;

    // ---------- 上传 ----------

    @Transactional
    public ObjectNode upload(Long scriptId, int shotIndex, MultipartFile file) {
        ScriptRow script = loadScriptOr404(scriptId);
        validateShotIndex(script, shotIndex);
        validateImageFile(file);

        String ext = pickExtFromContentType(file.getContentType());
        String objectKey = String.format("scripts/%d/shot-%d/preview.%s",
                script.getId(), shotIndex, ext);

        StorageClient storage = storageFactory.getForCurrentTenant();
        try (InputStream in = file.getInputStream()) {
            storage.put(objectKey, in, file.getSize(), file.getContentType());
        } catch (Exception e) {
            log.error("[shot-preview] upload failed scriptId={} shotIndex={}", scriptId, shotIndex, e);
            throw ErrorCode.SHOT_PREVIEW_UPLOAD_FAILED.toException();
        }

        String url = storage.publicUrl(objectKey);
        return writePreview(script, shotIndex, url);
    }

    // ---------- 从关联素材自动抽帧 ----------

    @Transactional
    public ObjectNode extract(Long scriptId, int shotIndex) {
        ScriptRow script = loadScriptOr404(scriptId);
        JsonNode shots = parseShots(script.getShotsJson());
        JsonNode shot = requireShot(shots, shotIndex);

        // 找第一个 assetRef(前端传的是业务码 AST-xxx)
        JsonNode refs = shot.path("assetRefs");
        String assetCode = null;
        String rangeStr = null;
        if (refs.isArray() && refs.size() > 0) {
            JsonNode first = refs.get(0);
            assetCode = first.path("assetId").asText(null);
            rangeStr = first.path("range").asText(null);
        }
        if (assetCode == null || assetCode.isBlank()) {
            throw ErrorCode.SHOT_PREVIEW_ASSET_MISSING.toException();
        }

        // 业务码 → 数字 PK,再走租户校验
        Long assetNumId = assetWriteMapper.findIdByAssetCode(assetCode);
        if (assetNumId == null || assetMapper.findIdInTenant(assetNumId) == null) {
            throw ErrorCode.SHOT_PREVIEW_ASSET_MISSING.toException();
        }

        Asset asset = assetWriteMapper.findForAi(assetNumId);
        if (asset == null) {
            throw ErrorCode.SHOT_PREVIEW_ASSET_MISSING.toException();
        }

        double atSec = parseRangeStartSeconds(rangeStr);
        Path workDir = Path.of(aiInfraProperties.getFfmpeg().getWorkDir(), "shot-previews").toAbsolutePath();
        Path outJpg = workDir.resolve(
                String.format("script-%d-shot-%d.jpg", script.getId(), shotIndex));

        try {
            Files.createDirectories(workDir);
            Path local = mediaFetcher.fetchToLocal(asset);
            ffmpegService.extractThumbnail(local, atSec, outJpg);
        } catch (Exception e) {
            log.error("[shot-preview] extract failed scriptId={} shotIndex={} asset={}",
                    scriptId, shotIndex, assetCode, e);
            throw ErrorCode.SHOT_PREVIEW_EXTRACT_FAILED.toException();
        }

        String objectKey = String.format("scripts/%d/shot-%d/preview.jpg",
                script.getId(), shotIndex);
        StorageClient storage = storageFactory.getForCurrentTenant();
        try (InputStream in = Files.newInputStream(outJpg)) {
            storage.put(objectKey, in, Files.size(outJpg), "image/jpeg");
        } catch (Exception e) {
            log.error("[shot-preview] upload extracted frame failed scriptId={} shotIndex={}",
                    scriptId, shotIndex, e);
            throw ErrorCode.SHOT_PREVIEW_UPLOAD_FAILED.toException();
        } finally {
            try { Files.deleteIfExists(outJpg); } catch (Exception ignored) {}
        }

        String url = storage.publicUrl(objectKey);
        return writePreview(script, shotIndex, url);
    }

    // ---------- 删除 ----------

    @Transactional
    public ObjectNode delete(Long scriptId, int shotIndex) {
        ScriptRow script = loadScriptOr404(scriptId);
        validateShotIndex(script, shotIndex);

        ObjectNode previews = parseShotPreviews(script.getShotPreviews());
        previews.remove(String.valueOf(shotIndex));
        persistPreviews(script, previews);
        // 对象存储里的孤儿文件暂不同步删除(生命周期短、成本低,日后统一回收)
        return presignMap(script.getId(), previews);
    }

    // ---------- 私有 ----------

    /**
     * 写入:DB 里放无签名 canonical URL(跟随 bucket 变更仍可用);
     * 响应返回 presigned URL,让浏览器 &lt;img&gt; 能直接加载(MinIO 默认非匿名读)。
     */
    private ObjectNode writePreview(ScriptRow script, int shotIndex, String url) {
        ObjectNode previews = parseShotPreviews(script.getShotPreviews());
        previews.put(String.valueOf(shotIndex), url);
        persistPreviews(script, previews);
        return presignMap(script.getId(), previews);
    }

    /**
     * 将 {idx: canonicalMinioUrl} 映射映射成 {idx: proxyUrl},
     * proxy URL 走 /api/v1/public/... 公开端点,无需登录 + 所有 IP/站点可访问。
     */
    private ObjectNode presignMap(Long scriptId, ObjectNode canonical) {
        ObjectNode out = objectMapper.createObjectNode();
        canonical.fields().forEachRemaining(e -> {
            String value = e.getValue().asText(null);
            if (value == null || value.isBlank()) return;
            out.put(e.getKey(), buildProxyUrl(scriptId, e.getKey()));
        });
        return out;
    }

    private static String buildProxyUrl(Long scriptId, String shotIndex) {
        return "/api/v1/public/scripts/" + scriptId + "/shots/" + shotIndex + "/preview-frame";
    }

    private void persistPreviews(ScriptRow script, ObjectNode previews) {
        String json;
        try {
            json = objectMapper.writeValueAsString(previews);
        } catch (JsonProcessingException e) {
            throw ErrorCode.INTERNAL_ERROR.toException();
        }
        int updated = scriptMapper.updateShotPreviews(
                script.getId(),
                TenantContext.orgId(),
                TenantContext.workspaceId(),
                json);
        if (updated == 0) {
            throw ErrorCode.SCRIPT_NOT_FOUND.toException();
        }
    }

    private ScriptRow loadScriptOr404(Long id) {
        if (TenantContext.orgId() == null || TenantContext.workspaceId() == null) {
            throw ErrorCode.SCRIPT_NOT_FOUND.toException();
        }
        ScriptRow row = scriptMapper.findById(id);
        if (row == null) {
            throw ErrorCode.SCRIPT_NOT_FOUND.toException();
        }
        return row;
    }

    private void validateShotIndex(ScriptRow script, int shotIndex) {
        if (shotIndex < 1) {
            throw ErrorCode.SHOT_INDEX_OUT_OF_RANGE.toException();
        }
        JsonNode shots = parseShots(script.getShotsJson());
        if (!shots.isArray() || shotIndex > shots.size()) {
            throw ErrorCode.SHOT_INDEX_OUT_OF_RANGE.toException();
        }
    }

    private JsonNode requireShot(JsonNode shots, int shotIndex) {
        if (!shots.isArray() || shotIndex < 1 || shotIndex > shots.size()) {
            throw ErrorCode.SHOT_INDEX_OUT_OF_RANGE.toException();
        }
        return shots.get(shotIndex - 1);
    }

    private JsonNode parseShots(String shotsJson) {
        if (shotsJson == null || shotsJson.isBlank()) {
            return objectMapper.createArrayNode();
        }
        try {
            return objectMapper.readTree(shotsJson);
        } catch (JsonProcessingException e) {
            return objectMapper.createArrayNode();
        }
    }

    private ObjectNode parseShotPreviews(String raw) {
        if (raw == null || raw.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode n = objectMapper.readTree(raw);
            if (n.isObject()) return (ObjectNode) n;
        } catch (JsonProcessingException ignored) {
        }
        return objectMapper.createObjectNode();
    }

    private void validateImageFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw ErrorCode.SHOT_PREVIEW_INVALID_FORMAT.toException();
        }
        String ct = file.getContentType();
        if (ct == null || !ALLOWED_CONTENT_TYPES.contains(ct.toLowerCase())) {
            throw ErrorCode.SHOT_PREVIEW_INVALID_FORMAT.toException();
        }
    }

    private static String pickExtFromContentType(String ct) {
        if (ct == null) return "jpg";
        return switch (ct.toLowerCase()) {
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> "jpg";
        };
    }

    /** 解析 "00:00-00:06" / "1:23-2:45" 起点为秒;缺失或不合法回落 0。 */
    private static double parseRangeStartSeconds(String range) {
        if (range == null || range.isBlank()) return 0.0;
        int dash = range.indexOf('-');
        String head = dash > 0 ? range.substring(0, dash).trim() : range.trim();
        if (head.isEmpty()) return 0.0;
        try {
            String[] p = head.split(":");
            if (p.length == 2) {
                return Integer.parseInt(p[0]) * 60.0 + Double.parseDouble(p[1]);
            }
            if (p.length == 3) {
                return Integer.parseInt(p[0]) * 3600.0
                        + Integer.parseInt(p[1]) * 60.0
                        + Double.parseDouble(p[2]);
            }
            return Double.parseDouble(head);
        } catch (Exception e) {
            return 0.0;
        }
    }
}
