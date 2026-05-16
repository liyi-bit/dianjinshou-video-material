package com.reels.module.breakdown.service;

import com.reels.common.CodeGenerator;
import com.reels.common.ErrorCode;
import com.reels.common.tenant.TenantContext;
import com.reels.module.breakdown.dto.HotspotCommentRequest;
import com.reels.module.breakdown.dto.HotspotCommentVo;
import com.reels.module.breakdown.entity.BreakdownHotspot;
import com.reels.module.breakdown.entity.BreakdownHotspotComment;
import com.reels.module.breakdown.mapper.BreakdownHotspotCommentMapper;
import com.reels.module.breakdown.mapper.BreakdownHotspotMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

/**
 * P05 拉片工作台 · 爆点评论 CRUD。
 * 所有写操作锁定爆点的 asset_id(租户隔离由 TenantSqlInterceptor 兜底,跨租户直接 404)。
 */
@Service
@RequiredArgsConstructor
public class BreakdownCommentService {

    private final BreakdownHotspotMapper hotspotMapper;
    private final BreakdownHotspotCommentMapper commentMapper;

    public List<HotspotCommentVo> list(String hotspotId) {
        // 确保爆点属于当前租户
        BreakdownHotspot hp = hotspotMapper.findByHotspotId(hotspotId);
        if (hp == null) {
            throw ErrorCode.HOTSPOT_NOT_FOUND.toException();
        }
        return commentMapper.listByHotspotId(hotspotId);
    }

    public HotspotCommentVo create(String hotspotId, HotspotCommentRequest req) {
        BreakdownHotspot hp = hotspotMapper.findByHotspotId(hotspotId);
        if (hp == null) {
            throw ErrorCode.HOTSPOT_NOT_FOUND.toException();
        }

        BreakdownHotspotComment row = new BreakdownHotspotComment();
        row.setCommentId(CodeGenerator.next("HSC"));
        row.setHotspotId(hotspotId);
        row.setAssetId(hp.getAssetId());
        row.setOrgId(TenantContext.orgId());
        row.setWorkspaceId(TenantContext.workspaceId());
        row.setParentId(req.getParentId());
        row.setContent(req.getContent());
        row.setMentions(req.getMentions() == null ? List.of() : Arrays.asList(req.getMentions()));
        row.setCreatedBy(TenantContext.userId());
        commentMapper.insert(row);

        // 回读带 join 用户名的 vo
        List<HotspotCommentVo> list = commentMapper.listByHotspotId(hotspotId);
        for (HotspotCommentVo v : list) {
            if (row.getCommentId().equals(v.getCommentId())) return v;
        }
        // 兜底(理论不会走到)
        HotspotCommentVo vo = new HotspotCommentVo();
        vo.setCommentId(row.getCommentId());
        vo.setHotspotId(hotspotId);
        vo.setContent(req.getContent());
        vo.setCreatedBy(row.getCreatedBy());
        return vo;
    }

    public HotspotCommentVo update(String commentId, HotspotCommentRequest req) {
        BreakdownHotspotComment existing = commentMapper.findByCommentId(commentId);
        if (existing == null) {
            throw ErrorCode.HOTSPOT_COMMENT_NOT_FOUND.toException();
        }
        Long currentUser = TenantContext.userId();
        if (currentUser == null || !currentUser.equals(existing.getCreatedBy())) {
            throw ErrorCode.HOTSPOT_COMMENT_NOT_AUTHOR.toException();
        }
        List<Long> mentions = req.getMentions() == null ? null : Arrays.asList(req.getMentions());
        commentMapper.updateContent(commentId, req.getContent(), mentions);

        // 回读 vo
        List<HotspotCommentVo> list = commentMapper.listByHotspotId(existing.getHotspotId());
        for (HotspotCommentVo v : list) {
            if (commentId.equals(v.getCommentId())) return v;
        }
        HotspotCommentVo vo = new HotspotCommentVo();
        vo.setCommentId(commentId);
        vo.setContent(req.getContent());
        return vo;
    }

    public void delete(String commentId) {
        BreakdownHotspotComment existing = commentMapper.findByCommentId(commentId);
        if (existing == null) {
            throw ErrorCode.HOTSPOT_COMMENT_NOT_FOUND.toException();
        }
        Long currentUser = TenantContext.userId();
        if (currentUser == null || !currentUser.equals(existing.getCreatedBy())) {
            // 本版简化:只允许作者自删;后续需要 ws_admin 豁免时再接权限
            throw ErrorCode.HOTSPOT_COMMENT_NOT_AUTHOR.toException();
        }
        commentMapper.deleteByCommentId(commentId);
    }
}
