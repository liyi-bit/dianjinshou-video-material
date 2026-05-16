package com.reels.module.asset.service;

import com.reels.common.ErrorCode;
import com.reels.common.PageResult;
import com.reels.common.tenant.TenantContext;
import com.reels.module.asset.dto.AssetDetailDTO;
import com.reels.module.asset.dto.AssetListItemDTO;
import com.reels.module.asset.dto.AssetListQuery;
import com.reels.module.asset.entity.AssetDetailRow;
import com.reels.module.asset.entity.AssetListRow;
import com.reels.module.asset.mapper.AssetMapper;
import com.reels.module.ai.entity.AiAnalysisResult;
import com.reels.module.ai.mapper.AiAnalysisResultMapper;
import com.reels.module.folder.entity.Folder;
import com.reels.module.folder.mapper.FolderMapper;
import com.reels.module.library.entity.Library;
import com.reels.module.library.mapper.LibraryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AssetQueryService {

    private static final Set<String> SORT_COLUMNS = Set.of("createdAt", "rating", "duration", "fileSize");
    private static final int MAX_SIZE = 200;

    private final AssetMapper assetMapper;
    private final LibraryMapper libraryMapper;
    private final FolderMapper folderMapper;
    private final AssetPresigner assetPresigner;
    private final AiAnalysisResultMapper aiAnalysisResultMapper;

    public PageResult<AssetListItemDTO> list(AssetListQuery q) {
        if (TenantContext.orgId() == null || TenantContext.workspaceId() == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
        if (q.getLibraryId() == null) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        // 校验 library 归属当前租户(走 rewriter)
        Library lib = libraryMapper.findById(q.getLibraryId());
        if (lib == null) {
            throw ErrorCode.LIBRARY_NOT_FOUND.toException();
        }

        int page = q.getPage() == null || q.getPage() < 1 ? 1 : q.getPage();
        int size = q.getSize() == null || q.getSize() < 1 ? 30 : Math.min(q.getSize(), MAX_SIZE);
        int offset = (page - 1) * size;

        String sortColumn = "createdAt";
        String sortDir = "desc";
        if (q.getSort() != null && !q.getSort().isBlank()) {
            String[] parts = q.getSort().split(":", 2);
            if (SORT_COLUMNS.contains(parts[0])) {
                sortColumn = parts[0];
            }
            if (parts.length == 2 && ("asc".equalsIgnoreCase(parts[1]))) {
                sortDir = "asc";
            }
        }

        String[] tagArray = null;
        if (q.getTags() != null && !q.getTags().isBlank()) {
            tagArray = q.getTags().split(",");
            for (int i = 0; i < tagArray.length; i++) {
                tagArray[i] = tagArray[i].trim();
            }
        }

        BigDecimal ratingMin = q.getRatingMin();

        // ── 快捷筛选 → 映射为 Mapper 参数 ──
        // V29 · 四状态互斥:全部走 review_status 单列,untagged 不再判 tags='{}'。
        String qf = q.getQuickFilter();
        boolean showDeleted = "trash".equals(qf);
        Integer recentDays = "recent".equals(qf) ? 7 : null;
        String[] reviewStatuses = null;
        if ("pending_review".equals(qf)) {
            reviewStatuses = new String[]{"not_analyzed", "analyzing"};
        } else if ("reviewed".equals(qf)) {
            reviewStatuses = new String[]{"analyzed"};
        } else if ("highlight".equals(qf)) {
            reviewStatuses = new String[]{"highlight"};
        } else if ("untagged".equals(qf)) {
            reviewStatuses = new String[]{"untagged"};
        }
        // untaggedOnly 参数保留用于向后兼容(false=不按空 tag 过滤),V29 后不再置 true。
        boolean untaggedOnly = false;

        // folderId → folderPath 翻译（递归包含子孙）
        String folderPath = null;
        if (q.getFolderId() != null) {
            Folder f = folderMapper.findById(q.getFolderId());
            if (f != null) {
                folderPath = f.getPath();
            }
        }

        String keyword = q.getKeyword();
        if (keyword != null) {
            keyword = keyword.trim();
            if (keyword.isEmpty()) keyword = null;
        }

        List<AssetListRow> rows = assetMapper.listByQuery(
                q.getLibraryId(), folderPath, tagArray, ratingMin,
                reviewStatuses, untaggedOnly, recentDays, keyword, showDeleted,
                sortColumn, sortDir, offset, size);
        long total = assetMapper.countByQuery(
                q.getLibraryId(), folderPath, tagArray, ratingMin,
                reviewStatuses, untaggedOnly, recentDays, keyword, showDeleted);

        // cross-cutting nit(qa→be 2026-04-11):列表页缩略图也必须走 presign,否则 AssetCard 裂图
        List<AssetListItemDTO> items = rows.stream().map(r -> {
            AssetListItemDTO dto = AssetListItemDTO.from(r);
            dto.setThumbnailUrl(assetPresigner.buildThumbnailUrl(dto.getThumbnailUrl()));
            return dto;
        }).toList();
        return PageResult.of(items, total, page, size);
    }

    /**
     * 快捷筛选各项计数。供侧栏 QuickFilters 显示角标。
     */
    public com.reels.module.asset.dto.FilterCountsDTO filterCounts(Long libraryId) {
        if (TenantContext.orgId() == null || TenantContext.workspaceId() == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
        if (libraryId == null) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        Library lib = libraryMapper.findById(libraryId);
        if (lib == null) {
            throw ErrorCode.LIBRARY_NOT_FOUND.toException();
        }
        return assetMapper.countByFilters(libraryId);
    }

    /**
     * GET /api/v1/assets/{id} 详情查询。
     * 走 TenantScoped 自动租户隔离;跨租户访问被改写成空集 → 抛 ASSET_NOT_FOUND(404005)。
     * playbackUrl 由 AssetPresigner 决定:upload 类走 MinIO presigned(TTL 600s),url 类返回外站直链。
     */
    public AssetDetailDTO getDetail(Long id) {
        if (TenantContext.orgId() == null || TenantContext.workspaceId() == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
        if (id == null || id <= 0) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        AssetDetailRow row = assetMapper.findDetailById(id);
        if (row == null) {
            throw ErrorCode.ASSET_NOT_FOUND.toException();
        }
        String playbackUrl = assetPresigner.buildPlaybackUrl(row.getSourceType(), row.getStorageUrl());
        String mimeType = assetPresigner.mimeTypeFor(row.getFormat());
        AssetDetailDTO dto = AssetDetailDTO.from(row, playbackUrl, mimeType);
        // cross-cutting nit(qa→be 2026-04-11):thumbnailUrl 也走 presign,修 fe <img> 403
        dto.setThumbnailUrl(assetPresigner.buildThumbnailUrl(dto.getThumbnailUrl()));

        // P2 视觉分析结果 —— 三种 AI 数据(P0 元数据 / P1 口播稿 / P2 视觉解析)完全独立,
        // 只要 ai_analysis_result 里有 P2 行就显示,不再依赖 asset.analysis_level 守卫
        // (历史 Bug:P1 跑完会把 analysis_level 降级为 'P1',导致 P2 数据被读路径藏起来)。
        AiAnalysisResult p2 = aiAnalysisResultMapper.findLatestByAssetAndLevel(id, "P2");
        if (p2 != null) {
            dto.setVisionTags(p2.getVisionTags() != null ? List.of(p2.getVisionTags()) : List.of());
            dto.setVisionSummary(p2.getVisionSummary());
            dto.setVisionRaw(p2.getVisionRaw());
            dto.setKeyframeUrls(p2.getKeyframeUrls() != null ? List.of(p2.getKeyframeUrls()) : List.of());
        }

        return dto;
    }
}
