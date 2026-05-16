package com.reels.module.script.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reels.infrastructure.storage.StorageClient;
import com.reels.infrastructure.storage.StorageClientFactory;
import com.reels.module.script.mapper.ScriptMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.InputStream;
import java.io.OutputStream;

/**
 * V43 · 脚本分镜预览帧的公开代理端点。
 *
 * <p>设计动机:
 *   · 用户要求"所有网站和 IP 都能访问",不要做任何限制
 *   · MinIO 默认 bucket 非匿名读,浏览器直连 403
 *   · 不想改 bucket policy(影响其他对象的安全性)
 *   · 走后端代理:前端用 &lt;img src="/api/v1/public/scripts/…"&gt; 直接显示,
 *     后端用 MinIO 凭据把字节流出来</p>
 *
 * <p>路径 {@code /api/v1/public/**} 已在 SaTokenConfig 放行,无需登录即可访问。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/public")
@RequiredArgsConstructor
public class ScriptShotPreviewPublicController {

    private final ScriptMapper scriptMapper;
    private final ObjectMapper objectMapper;
    private final StorageClientFactory storageFactory;

    @GetMapping("/scripts/{scriptId}/shots/{shotIndex}/preview-frame")
    public void streamPreview(@PathVariable Long scriptId,
                              @PathVariable int shotIndex,
                              HttpServletResponse response) throws Exception {
        // 任意 origin 都可嵌 <img>;同时支持 fetch/canvas 跨域读取
        response.setHeader("Access-Control-Allow-Origin", "*");

        String previewsJson = scriptMapper.findShotPreviewsJsonRaw(scriptId);
        if (previewsJson == null || previewsJson.isBlank()) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        JsonNode node = objectMapper.readTree(previewsJson);
        if (!node.isObject()) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        String storedUrl = node.path(String.valueOf(shotIndex)).asText(null);
        if (storedUrl == null || storedUrl.isBlank()) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        // 兜底:历史 DB 里可能还有带 ?X-Amz-... 的脏 URL,砍掉 query 再按 canonical 处理
        int q = storedUrl.indexOf('?');
        if (q >= 0) storedUrl = storedUrl.substring(0, q);

        // 解析存储 key:先试全局 client,再试非活跃 client(legacy MinIO 兜底)
        StorageClient storage = storageFactory.getGlobal();
        String key = storage.extractKey(storedUrl);
        if (key == null) {
            StorageClient legacy = storageFactory.getLegacy();
            if (legacy != null) {
                key = legacy.extractKey(storedUrl);
                if (key != null) storage = legacy;
            }
        }
        if (key == null) {
            log.warn("[public-preview] cannot resolve storage key scriptId={} shot={} url={}",
                    scriptId, shotIndex, storedUrl);
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        response.setContentType(contentTypeOf(key));
        response.setHeader("Cache-Control", "public, max-age=3600");
        try (InputStream in = storage.get(key);
             OutputStream out = response.getOutputStream()) {
            StreamUtils.copy(in, out);
        } catch (Exception e) {
            log.warn("[public-preview] stream failed scriptId={} shot={} key={}: {}",
                    scriptId, shotIndex, key, e.getMessage());
            if (!response.isCommitted()) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
            }
        }
    }

    private static String contentTypeOf(String key) {
        String lower = key.toLowerCase();
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        return "image/jpeg";
    }
}
