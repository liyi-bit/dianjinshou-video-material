package com.reels.module.asset.service;

import com.reels.common.CodeGenerator;
import com.reels.common.ErrorCode;
import com.reels.common.tenant.TenantContext;
import com.reels.infrastructure.storage.StorageClient;
import com.reels.infrastructure.storage.StorageClientFactory;
import com.reels.module.asset.dto.AssetDetailDTO;
import com.reels.module.asset.dto.BatchOpResultDTO;
import com.reels.module.asset.dto.UpdateAssetRequest;
import com.reels.module.asset.entity.AssetStorageRef;
import com.reels.module.asset.mapper.AssetMapper;
import com.reels.module.asset.mapper.AssetWriteMapper;
import com.reels.module.tag.service.TagService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class AssetCommandService {

    private final AssetMapper assetMapper;
    private final AssetWriteMapper assetWriteMapper;
    private final TagService tagService;
    private final AssetQueryService assetQueryService;
    private final StorageClientFactory storageClientFactory;

    /**
     * 替换素材的全部标签(覆盖写)。
     * 同时更新 tag_preset.usage_count。
     */
    public List<String> updateTags(Long assetId, List<String> newTags) {
        ensureTenant();
        // 校验素材存在且属于当前租户
        String[] oldTags = assetMapper.findTagsById(assetId);
        if (oldTags == null) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }

        List<String> cleaned = newTags.stream()
                .filter(t -> t != null && !t.isBlank())
                .map(String::trim)
                .distinct()
                .toList();

        assetMapper.updateTags(assetId, cleaned.toArray(String[]::new));

        // 更新 usage_count:新增的 +1,移除的 -1
        Set<String> oldSet = new HashSet<>(Arrays.asList(oldTags));
        Set<String> newSet = new HashSet<>(cleaned);
        for (String tag : newSet) {
            if (!oldSet.contains(tag)) tagService.incrementUsage(tag, 1);
        }
        for (String tag : oldSet) {
            if (!newSet.contains(tag)) tagService.incrementUsage(tag, -1);
        }

        return cleaned;
    }

    /**
     * 批量给多个素材追加标签(OR 合并,不覆盖已有)。
     */
    public int batchAddTags(List<Long> assetIds, List<String> tags) {
        ensureTenant();
        if (assetIds == null || assetIds.isEmpty() || tags == null || tags.isEmpty()) {
            return 0;
        }
        List<String> cleaned = tags.stream()
                .filter(t -> t != null && !t.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        if (cleaned.isEmpty()) return 0;

        // 校验 ids 都属于当前租户
        List<Long> validIds = assetMapper.findIdsInTenant(assetIds);
        String[] tagArray = cleaned.toArray(String[]::new);
        int updated = 0;
        for (Long id : validIds) {
            updated += assetMapper.appendTags(id, tagArray);
        }

        // 每个标签 usage +N
        for (String tag : cleaned) {
            tagService.incrementUsage(tag, validIds.size());
        }

        return updated;
    }

    /**
     * 软删单条。跨租户或已删除 → ASSET_NOT_FOUND。
     */
    public void softDelete(Long assetId) {
        ensureTenant();
        Long existing = assetMapper.findIdInTenant(assetId);
        if (existing == null) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }
        assetMapper.softDeleteById(assetId);
    }

    /**
     * 原子递增素材下载次数。跨租户 → ASSET_NOT_FOUND(404005);
     * 素材已软删 → 静默 no-op(与 softDelete 幂等语义一致,不回写 404)。
     * 并发安全由 PostgreSQL 行锁保证,无需应用层加锁。
     */
    public void incrementDownloadCount(Long assetId) {
        ensureTenant();
        Long existing = assetMapper.findIdInTenant(assetId);
        if (existing == null) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }
        assetMapper.incrementDownloadCount(assetId);
    }

    /**
     * 批量软删。越权或不存在 id 自动 skip,不暴露差异。
     * 返回 {affected:实际软删数量, skipped:被跳过的数量(含已删/不存在/越权)}
     */
    public BatchOpResultDTO batchSoftDelete(List<Long> assetIds) {
        ensureTenant();
        if (assetIds == null || assetIds.isEmpty()) {
            return new BatchOpResultDTO(0, 0);
        }
        List<Long> validIds = assetMapper.findIdsInTenant(assetIds);
        if (validIds.isEmpty()) {
            return new BatchOpResultDTO(0, assetIds.size());
        }
        int affected = assetMapper.softDeleteBatch(validIds);
        int skipped = assetIds.size() - affected;
        return new BatchOpResultDTO(affected, skipped);
    }

    /**
     * 恢复单条(从回收站)。跨租户或非回收站状态 → 0 行(幂等)。
     */
    public void restore(Long assetId) {
        ensureTenant();
        Long existing = assetMapper.findIdInTenant(assetId);
        if (existing == null) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }
        assetMapper.restoreById(assetId);
    }

    public BatchOpResultDTO batchRestore(List<Long> assetIds) {
        ensureTenant();
        if (assetIds == null || assetIds.isEmpty()) {
            return new BatchOpResultDTO(0, 0);
        }
        List<Long> validIds = assetMapper.findIdsInTenant(assetIds);
        if (validIds.isEmpty()) {
            return new BatchOpResultDTO(0, assetIds.size());
        }
        int affected = assetMapper.restoreBatch(validIds);
        int skipped = assetIds.size() - affected;
        return new BatchOpResultDTO(affected, skipped);
    }

    /**
     * 元数据更新(title / notes 白名单)。返回更新后的详情。
     */
    public AssetDetailDTO updateMeta(Long assetId, UpdateAssetRequest req) {
        ensureTenant();
        Long existing = assetMapper.findIdInTenant(assetId);
        if (existing == null) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }

        String title = req.getTitle();
        if (title != null) {
            title = title.trim();
            if (title.isEmpty() || title.length() > 200) {
                throw ErrorCode.INVALID_PARAM.toException();
            }
        }
        String notes = req.getNotes();
        if (notes != null && notes.length() > 4000) {
            throw ErrorCode.INVALID_PARAM.toException();
        }

        // 全 null → 无需更新,直接回读
        if (title != null || notes != null) {
            assetMapper.updateMeta(assetId, title, notes);
        }
        return assetQueryService.getDetail(assetId);
    }

    /**
     * V29 · 快捷筛选四状态互斥 —— 用户在素材库右键切换 review_status。
     * 允许值:untagged / not_analyzed / analyzed / highlight。
     * analyzing 是拉片中的中间态,不允许手动切换(由后台管线维护)。
     */
    private static final Set<String> ALLOWED_REVIEW_STATUS = Set.of(
            "untagged", "not_analyzed", "analyzed", "highlight");

    public AssetDetailDTO updateReviewStatus(Long assetId, String status) {
        ensureTenant();
        if (status == null || !ALLOWED_REVIEW_STATUS.contains(status)) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        Long existing = assetMapper.findIdInTenant(assetId);
        if (existing == null) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }
        assetWriteMapper.updateReviewStatus(assetId, status);
        return assetQueryService.getDetail(assetId);
    }

    public int batchUpdateReviewStatus(List<Long> assetIds, String status) {
        ensureTenant();
        if (status == null || !ALLOWED_REVIEW_STATUS.contains(status)) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        if (assetIds == null || assetIds.isEmpty()) return 0;
        List<Long> validIds = assetMapper.findIdsInTenant(assetIds);
        int updated = 0;
        for (Long id : validIds) {
            updated += assetWriteMapper.updateReviewStatus(id, status);
        }
        return updated;
    }

    /**
     * 创建素材副本。共享底层文件(零拷贝),仅复制 asset 行 + asset_folder_rels;
     * 重置 AI / 拉片状态,保留 tags / 社交指标 / 作者元数据。
     * 跨租户或源已删除 → ASSET_NOT_FOUND。
     */
    @Transactional
    public AssetDetailDTO duplicate(Long sourceId) {
        ensureTenant();
        Long existing = assetMapper.findIdInTenant(sourceId);
        if (existing == null) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }

        // 1. 读源标题用于生成新标题(走详情查询,统一走 TenantScoped)
        AssetDetailDTO source = assetQueryService.getDetail(sourceId);
        String newTitle = source.getTitle() + " (副本)";
        if (newTitle.length() > 200) {
            // 标题截断到上限 200,保留尾缀
            String suffix = " (副本)";
            int keep = 200 - suffix.length();
            newTitle = source.getTitle().substring(0, Math.max(0, keep)) + suffix;
        }

        String newAssetCode = generateAssetCode();
        Long createdBy = TenantContext.userId();

        int inserted = assetWriteMapper.duplicateAsset(sourceId, newAssetCode, newTitle, createdBy);
        if (inserted == 0) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }

        Long newId = assetWriteMapper.findIdByAssetCode(newAssetCode);
        if (newId == null) {
            throw ErrorCode.INTERNAL_ERROR.toException();
        }

        // 2. 复制多文件夹关联(asset_folder_rels)
        assetWriteMapper.copyFolderRels(sourceId, newId);

        // 3. 返回副本详情
        return assetQueryService.getDetail(newId);
    }

    /** AST-YYYY-MM-NNNNN 副本编号(与上传路径同款) */
    private static String generateAssetCode() {
        String ym = OffsetDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
        String rnd = CodeGenerator.next("X").substring(2);
        return "AST-" + ym + "-" + rnd.substring(0, 5);
    }

    private void ensureTenant() {
        if (TenantContext.orgId() == null || TenantContext.workspaceId() == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
    }

    // ──────────────────────────────────────────────────────────────────────
    // 永久删除(彻底删除)— 物理 DELETE + 级联清理子表 + 异步清理对象存储
    // ──────────────────────────────────────────────────────────────────────

    /**
     * 批量永久删除已在回收站的素材。
     *
     * <p>流程:
     * <ol>
     *   <li>过滤非法 id(越权 / 不在回收站)→ 计入 skipped</li>
     *   <li>过滤被成品引用的 id(finals / final_asset_usage)→ 计入 skipped</li>
     *   <li>查出 storage_url + thumbnail_url 存储 key,暂存</li>
     *   <li>事务内:清 breakdown_hotspot_comment / breakdown_hotspot / breakdown_hotspot_task,
     *       再 DELETE FROM asset(DB 级联清 asset_folder_rels / asset_phashes /
     *       ai_parse_task / ai_analysis_result)</li>
     *   <li>事务提交后异步清对象存储(失败不回滚,DB 事实为准)</li>
     * </ol>
     */
    @Transactional
    public BatchOpResultDTO batchPermanentDelete(List<Long> assetIds) {
        ensureTenant();
        if (assetIds == null || assetIds.isEmpty()) {
            return new BatchOpResultDTO(0, 0);
        }
        int requested = assetIds.size();

        // 1. 租户 + 回收站双重校验
        List<Long> trashedIds = assetMapper.findTrashedIdsInTenant(assetIds);
        if (trashedIds.isEmpty()) {
            return new BatchOpResultDTO(0, requested);
        }

        // 2. 过滤被成品引用的
        List<Long> usedByFinals = assetMapper.findIdsUsedByFinals(trashedIds);
        Set<Long> usedSet = new HashSet<>(usedByFinals);
        List<Long> deletable = trashedIds.stream()
                .filter(id -> !usedSet.contains(id))
                .toList();

        if (deletable.isEmpty()) {
            return new BatchOpResultDTO(0, requested);
        }

        // 3. 捞对象存储 key
        List<AssetStorageRef> storageRefs = assetMapper.findStorageRefsByIds(deletable);

        // 4. 级联清 breakdown_*(FK 无 cascade)
        assetMapper.deleteHotspotCommentsByAssetIds(deletable);
        assetMapper.deleteHotspotsByAssetIds(deletable);
        assetMapper.deleteHotspotTasksByAssetIds(deletable);

        // 5. 物理 DELETE asset(DB 级联清 asset_folder_rels / asset_phashes /
        //    ai_parse_task / ai_analysis_result)
        int affected = assetMapper.permanentDeleteBatch(deletable);

        // 6. 事务提交后异步清对象存储
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        org.springframework.transaction.support.TransactionSynchronizationManager
                .registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        scheduleStorageCleanup(storageRefs, orgId, wsId);
                    }
                });

        int skipped = requested - affected;
        return new BatchOpResultDTO(affected, skipped);
    }

    /**
     * 清空回收站:一次清理当前租户 · 指定素材库下所有已软删的素材。
     * libraryId 为 null 时清理整个 workspace 的回收站。
     */
    @Transactional
    public BatchOpResultDTO emptyTrash(Long libraryId) {
        ensureTenant();
        List<Long> allTrashed = assetMapper.findAllTrashedIds(libraryId);
        if (allTrashed.isEmpty()) {
            return new BatchOpResultDTO(0, 0);
        }
        return batchPermanentDelete(allTrashed);
    }

    /** 永久删除单条 */
    public void permanentDelete(Long assetId) {
        BatchOpResultDTO r = batchPermanentDelete(List.of(assetId));
        if (r.getAffected() == 0) {
            // 不存在 / 未在回收站 / 被成品引用 — 统一 404005(不暴露差异)
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }
    }

    /**
     * 异步删对象存储对象。每个 key 独立 try/catch,单个失败不影响其他,也不回滚 DB。
     * storageClient.delete 实现为 idempotent(对象不存在不抛异常),所以失败重试是安全的。
     */
    private void scheduleStorageCleanup(List<AssetStorageRef> refs, Long orgId, Long wsId) {
        if (refs == null || refs.isEmpty()) return;
        CompletableFuture.runAsync(() -> {
            StorageClient primary = storageClientFactory.getForTenant(orgId, wsId);
            StorageClient fallback = storageClientFactory.getInactive();
            for (AssetStorageRef ref : refs) {
                deleteByPublicUrl(primary, fallback, ref.getStorageUrl());
                deleteByPublicUrl(primary, fallback, ref.getThumbnailUrl());
            }
        }).orTimeout(60, TimeUnit.SECONDS).exceptionally(ex -> {
            log.warn("[asset-permanent-delete] async storage cleanup failed: {}", ex.getMessage(), ex);
            return null;
        });
    }

    private void deleteByPublicUrl(StorageClient primary, StorageClient fallback, String url) {
        if (url == null || url.isBlank()) return;
        // 对本应当跳过的外站直链(author 头像等)也会走到这里,extractKey 返回 null 就跳过
        StorageClient client = null;
        String key = null;
        try {
            key = primary.extractKey(url);
            if (key != null) client = primary;
        } catch (Exception ignored) {}
        if (client == null && fallback != null) {
            try {
                key = fallback.extractKey(url);
                if (key != null) client = fallback;
            } catch (Exception ignored) {}
        }
        if (client == null || key == null) {
            log.debug("[asset-permanent-delete] skip unknown url: {}", url);
            return;
        }
        try {
            client.delete(key);
            log.debug("[asset-permanent-delete] deleted object key={}", key);
        } catch (Exception e) {
            log.warn("[asset-permanent-delete] failed to delete object key={}: {}", key, e.getMessage());
        }
    }
}
