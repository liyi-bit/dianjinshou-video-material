package com.reels.module.finals.service;

import com.reels.common.ErrorCode;
import com.reels.common.PageResult;
import com.reels.common.tenant.TenantContext;
import com.reels.module.asset.entity.AssetDetailRow;
import com.reels.module.asset.mapper.AssetMapper;
import com.reels.module.asset.service.AssetPresigner;
import com.reels.module.finals.dto.CreateFinalsRequest;
import com.reels.module.finals.dto.FinalsDetailDTO;
import com.reels.module.finals.dto.FinalsListItemDTO;
import com.reels.module.finals.dto.FinalsListQuery;
import com.reels.module.finals.dto.FinalsUsedAssetDTO;
import com.reels.module.finals.dto.SubmitFinalReviewResponseDTO;
import com.reels.module.finals.dto.UpdateFinalsRequest;
import com.reels.module.finals.entity.FinalAssetUsageRow;
import com.reels.module.finals.entity.FinalsRow;
import com.reels.module.finals.mapper.FinalAssetUsageMapper;
import com.reels.module.finals.mapper.FinalsMapper;
import com.reels.module.review.service.ReviewRef;
import com.reels.module.review.service.ReviewService;
import com.reels.module.script.dto.SubmitReviewRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class FinalsService {

    private static final Set<String> SORT_WHITELIST = Set.of(
        "updatedAt:desc", "updatedAt:asc",
        "createdAt:desc", "createdAt:asc",
        "title:asc", "title:desc"
    );
    private static final Set<String> EDITABLE_STATUS = Set.of("draft", "rejected");
    private static final SecureRandom RAND = new SecureRandom();
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private final FinalsMapper finalsMapper;
    private final FinalAssetUsageMapper usageMapper;
    private final AssetMapper assetMapper;
    private final AssetPresigner presigner;
    private final ReviewService reviewService;

    // ---------- list ----------

    public PageResult<FinalsListItemDTO> list(FinalsListQuery q) {
        requireContext();
        int page = q.getPage() == null || q.getPage() < 1 ? 1 : q.getPage();
        int size = q.getSize() == null || q.getSize() < 1 ? 30 : Math.min(q.getSize(), 200);
        int offset = (page - 1) * size;
        String sort = q.getSort() != null && SORT_WHITELIST.contains(q.getSort())
            ? q.getSort() : "updatedAt:desc";

        // F5: creator/editor 限制只能看自己的
        Long creatorId = enforceScopeFilter(q.getCreatorId());

        String keyword = trimOrNull(q.getKeyword());
        String status = trimOrNull(q.getStatus());

        long total = finalsMapper.countByQuery(status, q.getScriptId(), creatorId, keyword, q.getCreatedAfter(), q.getCreatedBefore());
        List<FinalsRow> rows = finalsMapper.listByQuery(
            status, q.getScriptId(), creatorId, keyword, q.getCreatedAfter(), q.getCreatedBefore(), sort, offset, size);

        List<FinalsListItemDTO> items = rows.stream().map(this::toListItem).toList();
        return PageResult.of(items, total, page, size);
    }

    // ---------- detail ----------

    public FinalsDetailDTO getDetail(Long id) {
        requireContext();
        FinalsRow row = loadFinalsOr404(id);
        checkReadPermission(row);

        List<FinalAssetUsageRow> usages = usageMapper.listByFinalId(row.getId());
        return toDetailDTO(row, usages);
    }

    // ---------- create ----------

    @Transactional
    public FinalsDetailDTO create(CreateFinalsRequest req) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        Long uid = TenantContext.userId();

        // 校验 video asset 存在且属于当前 workspace
        AssetDetailRow videoAsset = assetMapper.findDetailById(req.getVideoAssetId());
        if (videoAsset == null) {
            throw ErrorCode.FINAL_VIDEO_ASSET_INVALID.toException();
        }

        // 校验 cover asset(若提供)
        if (req.getCoverAssetId() != null) {
            AssetDetailRow coverAsset = assetMapper.findDetailById(req.getCoverAssetId());
            if (coverAsset == null) {
                throw ErrorCode.FINAL_VIDEO_ASSET_INVALID.toException();
            }
        }

        // 校验 script(若提供):依赖 FK 约束 → 若 scriptId 不存在则 INSERT 抛
        // DataIntegrityViolationException,GlobalExceptionHandler 会 → 500。
        // 为友好错误码,由 FinalsMapper 内嵌 exists 查询,此处暂跳过(FK 保障数据一致性)。
        // M3 可加显式校验: scriptMapper.findById(scriptId) → null → 400023

        FinalsRow row = new FinalsRow();
        row.setFinalId(generateFinalId());
        row.setOrgId(orgId);
        row.setWorkspaceId(wsId);
        row.setTitle(req.getTitle().trim());
        row.setDescription(req.getDescription());
        row.setScriptId(req.getScriptId());
        row.setVideoAssetId(req.getVideoAssetId());
        row.setCoverAssetId(req.getCoverAssetId());
        row.setDurationSeconds(videoAsset.getDuration());
        row.setStatus("draft");
        row.setCreatedBy(uid);
        finalsMapper.insert(row);

        // 批量写素材引用
        if (req.getUsedAssetIds() != null && !req.getUsedAssetIds().isEmpty()) {
            Set<Long> deduped = new LinkedHashSet<>(req.getUsedAssetIds());
            for (Long assetId : deduped) {
                FinalAssetUsageRow usage = new FinalAssetUsageRow();
                usage.setFinalId(row.getId());
                usage.setAssetId(assetId);
                usage.setSource("script");
                usageMapper.insert(usage);
            }
        }

        List<FinalAssetUsageRow> usages = usageMapper.listByFinalId(row.getId());
        return toDetailDTO(row, usages);
    }

    // ---------- update ----------

    @Transactional
    public FinalsDetailDTO update(Long id, UpdateFinalsRequest req) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();

        FinalsRow row = loadFinalsOr404(id);
        checkEditPermission(row);

        if (!EDITABLE_STATUS.contains(row.getStatus())) {
            throw ErrorCode.FINAL_STATUS_NOT_EDITABLE.toException();
        }

        // patch 语义:只更新非 null 字段
        if (req.getTitle() != null && !req.getTitle().isBlank()) {
            row.setTitle(req.getTitle().trim());
        }
        if (req.getDescription() != null) {
            row.setDescription(req.getDescription());
        }
        if (req.isCoverAssetIdPresent()) {
            row.setCoverAssetId(req.getCoverAssetId());  // 允许传 null 清空
        }

        // rejected 态更新后自动回到 draft
        if ("rejected".equals(row.getStatus())) {
            row.setStatus("draft");
        }

        row.setOrgId(orgId);
        row.setWorkspaceId(wsId);
        finalsMapper.updateMeta(row);

        // 重新加载(含 JOIN 字段)
        FinalsRow updated = loadFinalsOr404(id);
        List<FinalAssetUsageRow> usages = usageMapper.listByFinalId(id);
        return toDetailDTO(updated, usages);
    }

    // ---------- delete ----------

    @Transactional
    public void delete(Long id) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();

        FinalsRow row = loadFinalsOr404(id);
        checkEditPermission(row);

        if (!EDITABLE_STATUS.contains(row.getStatus())) {
            throw ErrorCode.FINAL_STATUS_NOT_EDITABLE.toException();
        }

        int n = finalsMapper.softDelete(id, orgId, wsId);
        if (n == 0) {
            throw ErrorCode.FINAL_NOT_FOUND.toException();
        }
    }

    // ---------- submit review ----------

    @Transactional
    public SubmitFinalReviewResponseDTO submitReview(Long id, SubmitReviewRequest req) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();

        FinalsRow row = loadFinalsOr404(id);
        checkEditPermission(row);

        if (!EDITABLE_STATUS.contains(row.getStatus())) {
            throw ErrorCode.FINAL_STATUS_NOT_EDITABLE.toException();
        }

        String urgency = (req != null && req.getUrgency() != null && !req.getUrgency().isBlank())
            ? req.getUrgency() : "normal";
        String note = req != null ? req.getNote() : null;
        Long reviewerId = req != null ? req.getReviewerId() : null;

        ReviewRef reviewRef = reviewService.createReviewForFinal(
            row.getId(), row.getFinalId(), row.getScriptVersion(), reviewerId, urgency, note);

        // 回写 status=pending_review + current_review_id
        finalsMapper.updateStatus(id, orgId, wsId, "pending_review", reviewRef.id());

        SubmitFinalReviewResponseDTO resp = new SubmitFinalReviewResponseDTO();
        resp.setId(row.getId());
        resp.setFinalId(row.getFinalId());
        resp.setStatus("pending_review");
        resp.setReviewId(reviewRef.reviewId());
        resp.setSubmittedAt(OffsetDateTime.now(ZoneOffset.UTC));
        return resp;
    }

    // ---------- get assets ----------

    public List<FinalsUsedAssetDTO> getAssets(Long id) {
        requireContext();
        FinalsRow row = loadFinalsOr404(id);
        checkReadPermission(row);
        List<FinalAssetUsageRow> usages = usageMapper.listByFinalId(id);
        return usages.stream().map(this::toUsedAssetDTO).toList();
    }

    // ---------- helpers ----------

    private void requireContext() {
        if (TenantContext.orgId() == null || TenantContext.workspaceId() == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
    }

    private FinalsRow loadFinalsOr404(Long id) {
        FinalsRow row = finalsMapper.findById(id);
        if (row == null) {
            throw ErrorCode.FINAL_NOT_FOUND.toException();
        }
        return row;
    }

    /**
     * creator/editor 只能读自己的,admin 全通(F5)。
     */
    private void checkReadPermission(FinalsRow row) {
        if (TenantContext.isSuperAdmin()) return;
        String role = TenantContext.role();
        if ("org_admin".equals(role) || "ws_admin".equals(role) || "reviewer".equals(role)) return;
        // creator / editor:仅自己的
        if (!row.getCreatedBy().equals(TenantContext.userId())) {
            throw ErrorCode.FINAL_NOT_FOUND.toException();
        }
    }

    /**
     * creator/editor 只能编辑自己的,admin 全通(F5)。
     */
    private void checkEditPermission(FinalsRow row) {
        if (TenantContext.isSuperAdmin()) return;
        String role = TenantContext.role();
        if ("org_admin".equals(role) || "ws_admin".equals(role)) return;
        if (!row.getCreatedBy().equals(TenantContext.userId())) {
            throw ErrorCode.FINAL_NOT_FOUND.toException();
        }
    }

    /**
     * F5 scope filter: creator/editor 强制 creatorId = currentUserId。
     */
    private Long enforceScopeFilter(Long requestedCreatorId) {
        if (TenantContext.isSuperAdmin()) return requestedCreatorId;
        String role = TenantContext.role();
        if ("org_admin".equals(role) || "ws_admin".equals(role) || "reviewer".equals(role)) {
            return requestedCreatorId;
        }
        // creator / editor:强制自己
        return TenantContext.userId();
    }

    private String trimOrNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private String generateFinalId() {
        java.time.OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        String ym = String.format("%04d-%02d", now.getYear(), now.getMonthValue());
        StringBuilder sb = new StringBuilder(5);
        for (int i = 0; i < 5; i++) {
            sb.append(HEX[RAND.nextInt(16)]);
        }
        return "FIN-" + ym + "-" + sb;
    }

    private Map<String, Object> creatorRef(Long id, String name) {
        return Map.of("id", id, "name", name != null ? name : "");
    }

    private FinalsListItemDTO toListItem(FinalsRow row) {
        FinalsListItemDTO dto = new FinalsListItemDTO();
        dto.setId(row.getId());
        dto.setFinalId(row.getFinalId());
        dto.setTitle(row.getTitle());
        dto.setStatus(row.getStatus());
        dto.setScriptId(row.getScriptId());
        dto.setScriptVersion(row.getScriptVersion());
        dto.setVideoAssetId(row.getVideoAssetId());
        dto.setDurationSeconds(row.getDurationSeconds());
        dto.setCurrentReviewId(row.getCurrentReviewId());
        dto.setLatestReviewScore(row.getLatestReviewScore());
        dto.setPublishCount(row.getPublishCount() != null ? row.getPublishCount() : 0);
        dto.setCreatedBy(creatorRef(row.getCreatedBy(), row.getCreatedByName()));
        dto.setCreatedAt(row.getCreatedAt());
        dto.setUpdatedAt(row.getUpdatedAt());
        // coverUrl: presign cover asset 的 thumbnail
        // 列表页用 cover asset 的 thumbnailUrl(不查详细,cover presign 留 detail 用)
        // 此处 coverUrl 暂 null,需要时前端走 detail 接口获取
        return dto;
    }

    private FinalsDetailDTO toDetailDTO(FinalsRow row, List<FinalAssetUsageRow> usages) {
        FinalsDetailDTO dto = new FinalsDetailDTO();
        dto.setId(row.getId());
        dto.setFinalId(row.getFinalId());
        dto.setOrgId(row.getOrgId());
        dto.setWorkspaceId(row.getWorkspaceId());
        dto.setTitle(row.getTitle());
        dto.setDescription(row.getDescription());
        dto.setScriptId(row.getScriptId());
        dto.setScriptVersion(row.getScriptVersion());
        dto.setScriptTitle(row.getScriptTitle());
        dto.setVideoAssetId(row.getVideoAssetId());
        dto.setCoverAssetId(row.getCoverAssetId());
        dto.setDurationSeconds(row.getDurationSeconds());
        dto.setStatus(row.getStatus());
        dto.setCurrentReviewId(row.getCurrentReviewId());
        dto.setLatestReviewScore(row.getLatestReviewScore());
        dto.setPublishedAt(row.getPublishedAt());
        dto.setPublishCount(row.getPublishCount() != null ? row.getPublishCount() : 0);
        dto.setCreatedBy(creatorRef(row.getCreatedBy(), row.getCreatedByName()));
        dto.setCreatedAt(row.getCreatedAt());
        dto.setUpdatedAt(row.getUpdatedAt());

        // presigned URLs:需要通过 asset id 查 storageUrl/thumbnailUrl
        // 列表中 videoUrl 和 coverUrl 用 AssetPresigner 出签名
        // 为避免 N+1,此处直接用 AssetMapper.findDetailById(videoAssetId)
        AssetDetailRow videoDetail = assetMapper.findDetailById(row.getVideoAssetId());
        if (videoDetail != null) {
            dto.setVideoUrl(presigner.buildPlaybackUrl(videoDetail.getSourceType(), videoDetail.getStorageUrl()));
            dto.setVideoFormat(videoDetail.getFormat());
        }
        if (row.getCoverAssetId() != null) {
            AssetDetailRow coverDetail = assetMapper.findDetailById(row.getCoverAssetId());
            if (coverDetail != null) {
                dto.setCoverUrl(presigner.buildThumbnailUrl(coverDetail.getThumbnailUrl()));
            }
        }

        dto.setUsedAssets(usages.stream().map(this::toUsedAssetDTO).toList());
        return dto;
    }

    private FinalsUsedAssetDTO toUsedAssetDTO(FinalAssetUsageRow u) {
        FinalsUsedAssetDTO dto = new FinalsUsedAssetDTO();
        dto.setId(u.getId());
        dto.setAssetId(u.getAssetId());
        dto.setAssetCode(u.getAssetCode());
        dto.setTitle(u.getAssetTitle());
        dto.setThumbnailUrl(presigner.buildThumbnailUrl(u.getThumbnailUrl()));
        dto.setDuration(u.getDuration());
        dto.setSource(u.getSource());
        dto.setUsageCreatedAt(u.getCreatedAt());
        return dto;
    }
}
