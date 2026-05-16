package com.reels.module.review.service;

import com.reels.common.ErrorCode;
import com.reels.common.PageResult;
import com.reels.common.tenant.TenantContext;
import com.reels.module.review.dto.AddCommentRequest;
import com.reels.module.review.dto.EditCommentRequest;
import com.reels.module.review.dto.NeighborDTO;
import com.reels.module.review.dto.ReviewCommentDTO;
import com.reels.module.review.dto.ReviewDetailDTO;
import com.reels.module.review.dto.ReviewListItemDTO;
import com.reels.module.review.dto.ReviewListQuery;
import com.reels.module.review.dto.StartReviewResponseDTO;
import com.reels.module.review.dto.VerdictRequest;
import com.reels.module.review.dto.VerdictResponseDTO;
import com.reels.module.review.entity.ReviewCommentRow;
import com.reels.module.review.entity.ReviewRow;
import com.reels.module.finals.mapper.FinalsMapper;
import com.reels.module.review.mapper.ReviewCommentMapper;
import com.reels.module.review.mapper.ReviewMapper;
import com.reels.module.script.mapper.ScriptMapper;
import com.reels.module.review.ws.ReviewWsSessionPool;
import com.reels.common.tenant.RolePermissionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReviewService {

    private static final Set<String> TERMINAL_STATUS = Set.of("approved", "conditional", "rejected");
    private static final SecureRandom RAND = new SecureRandom();
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private final ReviewMapper reviewMapper;
    private final ReviewCommentMapper commentMapper;
    private final ReviewNotificationService notificationService;
    private final ReviewWsSessionPool wsPool;
    private final FinalsMapper finalsMapper;
    private final ScriptMapper scriptMapper;
    private final RolePermissionMapper rolePermissionMapper;

    // ---------- list / detail ----------

    public PageResult<ReviewListItemDTO> list(ReviewListQuery q) {
        requireContext();
        int page = (q.getPage() == null || q.getPage() < 1) ? 1 : q.getPage();
        int size = (q.getSize() == null || q.getSize() < 1) ? 30 : Math.min(q.getSize(), 200);
        int offset = (page - 1) * size;
        String sort = (q.getSort() == null || q.getSort().isBlank()) ? "urgency_created" : q.getSort();

        // creator 强制只看自己提交的(F5)
        // reviewer/editor/operator 强制只看自己参与的(submitter 或 reviewer),与 checkReadAccess 保持一致
        // admin/super 全通
        String scope = q.getScope();
        String role = TenantContext.role();
        boolean isSuper = TenantContext.isSuperAdmin();
        Long uid = TenantContext.userId();

        Long submitterFilter = null;
        Long reviewerFilter = null;
        Long involvedUserFilter = null;

        boolean isAdmin = isSuper
                || "org_admin".equals(role)
                || "ws_admin".equals(role);

        if (!isAdmin && "creator".equals(role)) {
            // creator 永远只能看自己提交的
            submitterFilter = uid;
        } else if (!isAdmin && scope == null) {
            // reviewer/editor/operator 未指定 scope → 默认只看自己参与的(与 detail 访问权限一致)
            involvedUserFilter = uid;
        } else if ("mine_submitted".equals(scope)) {
            submitterFilter = uid;
        } else if ("mine_assigned".equals(scope)) {
            reviewerFilter = uid;
        }

        List<ReviewRow> rows = reviewMapper.listByQuery(
                q.getStatus(), q.getType(), q.getUrgency(),
                submitterFilter, reviewerFilter, involvedUserFilter,
                q.getCreatedAfter(), q.getCreatedBefore(), sort, offset, size);
        long total = reviewMapper.countByQuery(
                q.getStatus(), q.getType(), q.getUrgency(), submitterFilter, reviewerFilter, involvedUserFilter,
                q.getCreatedAfter(), q.getCreatedBefore());

        List<ReviewListItemDTO> items = rows.stream().map(this::toListItem).toList();
        return PageResult.of(items, total, page, size);
    }

    public ReviewDetailDTO getDetail(Long id) {
        requireContext();
        ReviewRow row = loadReviewOr404(id);
        checkReadAccess(row);

        ReviewDetailDTO dto = toDetailDTO(row);
        List<ReviewCommentRow> comments = commentMapper.listByReviewId(row.getId());
        dto.setComments(comments.stream().map(this::toCommentDTO).toList());

        // 成片审核:补关联脚本元信息,给前端右栏脚本跟读面板用(V32 审核-脚本同步)
        if ("final".equals(row.getTargetType()) && row.getTargetId() != null) {
            com.reels.module.finals.entity.FinalsRow finalRow = finalsMapper.findById(row.getTargetId());
            if (finalRow != null) {
                dto.setScriptId(finalRow.getScriptId());
                dto.setScriptTitle(finalRow.getScriptTitle());
            }
        }

        // 改造 11:同 target 的上一次 rejected 评审 → 顶部"上次退回原因"横幅
        if (row.getTargetId() != null && row.getTargetType() != null) {
            Map<String, Object> prev = reviewMapper.findLastRejected(
                    row.getTargetType(), row.getTargetId(), row.getId());
            if (prev != null) {
                Object reason = prev.get("reason");
                if (reason != null) {
                    dto.setLastRejectReason(reason.toString());
                    Object version = prev.get("version");
                    if (version != null) dto.setLastRejectVersion(version.toString());
                    Object reviewer = prev.get("reviewer_name");
                    if (reviewer != null) dto.setLastRejectReviewer(reviewer.toString());
                    Object resolvedAt = prev.get("resolved_at");
                    if (resolvedAt instanceof OffsetDateTime) {
                        dto.setLastRejectAt((OffsetDateTime) resolvedAt);
                    } else if (resolvedAt instanceof java.time.Instant) {
                        dto.setLastRejectAt(((java.time.Instant) resolvedAt).atOffset(ZoneOffset.UTC));
                    }
                }
            }
        }
        return dto;
    }

    // ---------- start ----------

    @Transactional
    public StartReviewResponseDTO start(Long id) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        Long uid = TenantContext.userId();

        ReviewRow row = loadReviewOr404(id);
        checkReviewWritePermission(row);

        boolean isReviewer = uid != null && uid.equals(row.getReviewerId());
        boolean isAdmin = TenantContext.isSuperAdmin()
                || "org_admin".equals(TenantContext.role())
                || "ws_admin".equals(TenantContext.role());

        // 任务 G:无人指派 reviewer 时,允许调用方(reviewer 或 admin)自指派
        if (row.getReviewerId() == null) {
            if (uid == null) {
                throw ErrorCode.NO_PERMISSION.toException();
            }
            int assigned = reviewMapper.assignReviewerIfAbsent(id, orgId, wsId, uid);
            if (assigned > 0) {
                row.setReviewerId(uid);
                isReviewer = true;
            }
        }
        if (!isReviewer && !isAdmin) {
            throw ErrorCode.NO_PERMISSION.toException();
        }

        if (!"pending".equals(row.getStatus())) {
            throw ErrorCode.REVIEW_STATUS_NOT_ALLOWED.toException();
        }

        int updated = reviewMapper.updateStatus(id, orgId, wsId, "in_review");
        if (updated == 0) {
            throw ErrorCode.REVIEW_NOT_FOUND.toException();
        }

        // 审核开始 → 同步源实体 status = in_review
        if ("script".equals(row.getTargetType()) && row.getTargetId() != null) {
            scriptMapper.updateStatus(row.getTargetId(), orgId, wsId,
                    "in_review", row.getTargetVersion());
        }
        if ("final".equals(row.getTargetType()) && row.getTargetId() != null) {
            finalsMapper.updateStatus(row.getTargetId(), orgId, wsId,
                    "in_review", id);
        }

        StartReviewResponseDTO resp = new StartReviewResponseDTO();
        resp.setId(id);
        resp.setReviewId(row.getReviewId());
        resp.setStatus("in_review");
        resp.setStartedAt(OffsetDateTime.now(ZoneOffset.UTC));

        wsPool.broadcast(id, wsEvent("review_started", id, Map.of(
                "reviewId", row.getReviewId(), "status", "in_review")));
        return resp;
    }

    // ---------- comments ----------

    @Transactional
    public ReviewCommentDTO addComment(Long reviewId, AddCommentRequest req) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        Long uid = TenantContext.userId();

        ReviewRow review = loadReviewOr404(reviewId);
        checkReviewWritePermission(review);
        checkWriteCommentAccess(review);
        assertNotTerminal(review);

        // 校验 parentCommentId:若非 null,必须属于同 review
        if (req.getParentCommentId() != null) {
            ReviewCommentRow parent = commentMapper.findById(req.getParentCommentId());
            if (parent == null || !reviewId.equals(parent.getReviewId())) {
                throw ErrorCode.REVIEW_COMMENT_NOT_FOUND.toException();
            }
        }

        // shot_index 与 timestamp_seconds 互斥:两者都填报 400001
        if (req.getShotIndex() != null && req.getTimestampSeconds() != null) {
            throw ErrorCode.INVALID_PARAM.toException();
        }

        ReviewCommentRow row = new ReviewCommentRow();
        row.setReviewId(reviewId);
        row.setOrgId(orgId);
        row.setWorkspaceId(wsId);
        row.setParentCommentId(req.getParentCommentId());
        row.setShotIndex(req.getShotIndex());
        row.setTimestampSeconds(req.getTimestampSeconds());
        row.setSeverity(req.getSeverity());
        row.setContent(req.getContent());
        row.setMentionedUserIds(req.getMentionedUserIds() == null
                ? Collections.emptyList() : req.getMentionedUserIds());
        row.setAuthorId(uid);
        commentMapper.insert(row);

        // @mention 通知(best-effort,不阻塞事务)
        if (row.getMentionedUserIds() != null && !row.getMentionedUserIds().isEmpty()) {
            notificationService.notifyMentioned(orgId, wsId, reviewId,
                    review.getReviewId(), uid, null,
                    req.getContent(), row.getMentionedUserIds());
        }

        ReviewCommentRow fresh = commentMapper.findById(row.getId());
        ReviewCommentDTO dto = toCommentDTO(fresh);
        wsPool.broadcast(reviewId, wsEvent("comment_added", reviewId, dto));
        return dto;
    }

    @Transactional
    public ReviewCommentDTO editComment(Long commentId, EditCommentRequest req) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        Long uid = TenantContext.userId();

        ReviewCommentRow row = commentMapper.findById(commentId);
        if (row == null) {
            throw ErrorCode.REVIEW_COMMENT_NOT_FOUND.toException();
        }
        // 只有作者可改
        if (!uid.equals(row.getAuthorId())) {
            throw ErrorCode.NO_PERMISSION.toException();
        }

        ReviewRow review = loadReviewOr404(row.getReviewId());
        checkReviewWritePermission(review);
        assertNotTerminal(review);

        String severity = req.getSeverity() == null ? row.getSeverity() : req.getSeverity();
        List<Long> mentioned = req.getMentionedUserIds() == null
                ? row.getMentionedUserIds() : req.getMentionedUserIds();

        int updated = commentMapper.updateContent(commentId, orgId, wsId,
                req.getContent(), severity, mentioned);
        if (updated == 0) {
            throw ErrorCode.REVIEW_COMMENT_NOT_FOUND.toException();
        }

        ReviewCommentRow fresh = commentMapper.findById(commentId);
        ReviewCommentDTO dto = toCommentDTO(fresh);
        wsPool.broadcast(review.getId(), wsEvent("comment_edited", review.getId(), dto));
        return dto;
    }

    @Transactional
    public Map<String, Object> resolveComment(Long commentId, boolean resolved) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        Long uid = TenantContext.userId();

        ReviewCommentRow row = commentMapper.findById(commentId);
        if (row == null) {
            throw ErrorCode.REVIEW_COMMENT_NOT_FOUND.toException();
        }
        ReviewRow review = loadReviewOr404(row.getReviewId());
        checkReviewWritePermission(review);
        assertNotTerminal(review);

        int updated = commentMapper.updateResolved(commentId, orgId, wsId, resolved, uid);
        if (updated == 0) {
            throw ErrorCode.REVIEW_COMMENT_NOT_FOUND.toException();
        }

        ReviewCommentRow fresh = commentMapper.findById(commentId);
        Map<String, Object> result = new HashMap<>();
        result.put("id", commentId);
        result.put("resolved", fresh.getResolved());
        result.put("resolvedAt", fresh.getResolvedAt());
        result.put("resolvedBy", fresh.getResolvedBy());

        wsPool.broadcast(review.getId(), wsEvent("comment_resolved", review.getId(), result));
        return result;
    }

    @Transactional
    public void deleteComment(Long commentId) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId  = TenantContext.workspaceId();
        Long uid   = TenantContext.userId();

        ReviewCommentRow row = commentMapper.findById(commentId);
        if (row == null) {
            throw ErrorCode.REVIEW_COMMENT_NOT_FOUND.toException();
        }
        // 只有作者可删
        if (!uid.equals(row.getAuthorId())) {
            throw ErrorCode.NO_PERMISSION.toException();
        }

        ReviewRow review = loadReviewOr404(row.getReviewId());
        checkReviewWritePermission(review);
        assertNotTerminal(review);

        int affected = commentMapper.softDelete(commentId, orgId, wsId);
        if (affected == 0) {
            throw ErrorCode.REVIEW_COMMENT_NOT_FOUND.toException();
        }
        wsPool.broadcast(review.getId(),
                wsEvent("comment_deleted", review.getId(),
                        Map.of("id", commentId)));
    }

    // ---------- verdict ----------

    @Transactional
    public VerdictResponseDTO submitVerdict(Long reviewId, VerdictRequest req) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        Long uid = TenantContext.userId();

        ReviewRow review = loadReviewOr404(reviewId);
        checkReviewWritePermission(review);

        // 必须是 reviewer 本人(super admin / ws_admin / org_admin 例外允许兜底)
        boolean isReviewer = uid != null && uid.equals(review.getReviewerId());
        boolean isAdmin = TenantContext.isSuperAdmin()
                || "org_admin".equals(TenantContext.role())
                || "ws_admin".equals(TenantContext.role());
        if (!isReviewer && !isAdmin) {
            throw ErrorCode.NO_PERMISSION.toException();
        }

        if (!"in_review".equals(review.getStatus())) {
            throw ErrorCode.REVIEW_STATUS_NOT_ALLOWED.toException();
        }

        int total = commentMapper.countTotal(reviewId);
        int resolved = commentMapper.countResolved(reviewId);
        int unresolvedCritical = commentMapper.countUnresolvedCritical(reviewId);

        // verdict 直接复用 status 枚举(approved/conditional/rejected)
        String newStatus = req.getVerdict();
        int updated = reviewMapper.updateVerdict(reviewId, orgId, wsId,
                newStatus, req.getVerdict(), req.getSummary(), req.getScore(), resolved, total);
        if (updated == 0) {
            throw ErrorCode.REVIEW_NOT_FOUND.toException();
        }

        // 成片审核 verdict 联动 finals.status
        // approved / conditional → finals=approved(可发布) | rejected → finals=rejected
        if ("final".equals(review.getTargetType()) && review.getTargetId() != null) {
            String finalStatus;
            switch (req.getVerdict()) {
                case "approved":
                case "conditional":
                    finalStatus = "approved";
                    break;
                case "rejected":
                    finalStatus = "rejected";
                    break;
                default:
                    finalStatus = null;
            }
            if (finalStatus != null) {
                finalsMapper.updateStatus(review.getTargetId(), orgId, wsId, finalStatus, reviewId);
            }
        }

        // 脚本审核 verdict 联动 script.status
        // approved → script=approved | conditional → script=conditional | rejected → script=rejected
        if ("script".equals(review.getTargetType()) && review.getTargetId() != null) {
            String scriptStatus = req.getVerdict(); // verdict 与 script status 枚举一致
            scriptMapper.updateStatus(review.getTargetId(), orgId, wsId,
                    scriptStatus, review.getTargetVersion());
        }

        VerdictResponseDTO resp = new VerdictResponseDTO();
        resp.setId(reviewId);
        resp.setReviewId(review.getReviewId());
        resp.setStatus(newStatus);
        resp.setVerdict(req.getVerdict());
        resp.setScore(req.getScore());
        resp.setResolvedComments(resolved);
        resp.setTotalComments(total);
        resp.setUnresolvedCritical(unresolvedCritical);

        wsPool.broadcast(reviewId, wsEvent("verdict_submitted", reviewId, resp));
        // 通知提交人审核结果
        notificationService.notifyVerdictGiven(orgId, wsId,
                reviewId, review.getReviewId(),
                review.getTargetTitle(), req.getVerdict(),
                uid, null, review.getSubmitterId());
        return resp;
    }

    // ---------- neighbors (UX-03) ----------

    public NeighborDTO getNeighbors(Long id) {
        requireContext();
        ReviewRow row = loadReviewOr404(id);
        checkReadAccess(row);

        Map<String, Object> result = reviewMapper.findNeighbors(
                id, TenantContext.orgId(), TenantContext.workspaceId(), row.getTargetType());

        NeighborDTO dto = new NeighborDTO();
        dto.setCurrent(new NeighborDTO.Ref(id, row.getReviewId()));

        if (result != null) {
            Object prevId = result.get("prev_id");
            Object prevReviewId = result.get("prev_review_id");
            Object nextId = result.get("next_id");
            Object nextReviewId = result.get("next_review_id");
            if (prevId != null) {
                dto.setPrev(new NeighborDTO.Ref(((Number) prevId).longValue(),
                        prevReviewId == null ? null : prevReviewId.toString()));
            }
            if (nextId != null) {
                dto.setNext(new NeighborDTO.Ref(((Number) nextId).longValue(),
                        nextReviewId == null ? null : nextReviewId.toString()));
            }
        }
        return dto;
    }

    // ---------- create from script submit (called by ScriptService) ----------

    /**
     * M2-002 submit-review 补全入口:ScriptService.submitForReview 事务内调用。
     * 返回 ReviewRef(id=pk, reviewId=业务码)。
     */
    public ReviewRef createReviewForScript(Long scriptId, String scriptBusinessId,
                                           String scriptVersion,
                                           Long reviewerIdOrNull,
                                           String urgency,
                                           String note) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        Long uid = TenantContext.userId();

        ReviewRow row = new ReviewRow();
        row.setReviewId(generateReviewId());
        row.setOrgId(orgId);
        row.setWorkspaceId(wsId);
        row.setTargetType("script");
        row.setTargetId(scriptId);
        row.setTargetVersion(scriptVersion);
        row.setSubmitterId(uid);
        row.setReviewerId(reviewerIdOrNull);
        row.setUrgency(urgency == null ? "normal" : urgency);
        row.setNote(note);
        row.setStatus("pending");
        reviewMapper.insert(row);

        // 通知被指派的 reviewer
        if (reviewerIdOrNull != null) {
            ReviewRow full = reviewMapper.findById(row.getId());
            notificationService.notifyReviewSubmitted(orgId, wsId,
                    row.getId(), row.getReviewId(),
                    full != null ? full.getTargetTitle() : null,
                    "script", uid, full != null ? full.getSubmitterName() : null,
                    reviewerIdOrNull);
        }

        return new ReviewRef(row.getId(), row.getReviewId());
    }

    /**
     * M2-011 submit-review 入口:FinalsService.submitReview 事务内调用。
     * 返回 ReviewRef(id=pk, reviewId=业务码)。
     */
    public ReviewRef createReviewForFinal(Long finalId, String finalBusinessId,
                                          String scriptVersion,
                                          Long reviewerIdOrNull,
                                          String urgency,
                                          String note) {
        requireContext();
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        Long uid = TenantContext.userId();

        ReviewRow row = new ReviewRow();
        row.setReviewId(generateReviewId());
        row.setOrgId(orgId);
        row.setWorkspaceId(wsId);
        row.setTargetType("final");
        row.setTargetId(finalId);
        row.setTargetVersion(scriptVersion);
        row.setSubmitterId(uid);
        row.setReviewerId(reviewerIdOrNull);
        row.setUrgency(urgency == null ? "normal" : urgency);
        row.setNote(note);
        row.setStatus("pending");
        reviewMapper.insert(row);

        // 通知被指派的 reviewer
        if (reviewerIdOrNull != null) {
            ReviewRow full = reviewMapper.findById(row.getId());
            notificationService.notifyReviewSubmitted(orgId, wsId,
                    row.getId(), row.getReviewId(),
                    full != null ? full.getTargetTitle() : null,
                    "final", uid, full != null ? full.getSubmitterName() : null,
                    reviewerIdOrNull);
        }

        return new ReviewRef(row.getId(), row.getReviewId());
    }

    // ---------- helpers ----------

    private void requireContext() {
        if (TenantContext.orgId() == null || TenantContext.workspaceId() == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
    }

    private ReviewRow loadReviewOr404(Long id) {
        ReviewRow row = reviewMapper.findById(id);
        if (row == null) {
            throw ErrorCode.REVIEW_NOT_FOUND.toException();
        }
        return row;
    }

    /** 读守护:creator 只看自己提交的 · reviewer 只看自己被派的 · admin 全通(F5) */
    private void checkReadAccess(ReviewRow review) {
        if (TenantContext.isSuperAdmin()) return;
        String role = TenantContext.role();
        if ("org_admin".equals(role) || "ws_admin".equals(role)) return;

        Long uid = TenantContext.userId();
        if (uid == null) {
            throw ErrorCode.REVIEW_NOT_FOUND.toException();
        }
        if ("creator".equals(role)) {
            if (!uid.equals(review.getSubmitterId())) {
                throw ErrorCode.REVIEW_NOT_FOUND.toException();
            }
            return;
        }
        // reviewer / editor / operator → 必须是 reviewer_id 或 submitter_id
        if (!uid.equals(review.getReviewerId()) && !uid.equals(review.getSubmitterId())) {
            throw ErrorCode.REVIEW_NOT_FOUND.toException();
        }
    }

    /** 写批注守护:admin/reviewer 可写 · submitter 不可写(除非也是 reviewer)· creator 不可写 */
    private void checkWriteCommentAccess(ReviewRow review) {
        if (TenantContext.isSuperAdmin()) return;
        String role = TenantContext.role();
        if ("org_admin".equals(role) || "ws_admin".equals(role) || "reviewer".equals(role)) return;

        throw ErrorCode.NO_PERMISSION.toException();
    }

    /**
     * 动态审核权限检查:按 review.target_type 决定所需权限。
     * script → review:script · final → review:video。
     * super admin / org_admin / ws_admin 直接放行。
     */
    private void checkReviewWritePermission(ReviewRow review) {
        if (TenantContext.isSuperAdmin()) return;
        String role = TenantContext.role();
        if ("org_admin".equals(role) || "ws_admin".equals(role)) return;

        String requiredPerm = "script".equals(review.getTargetType())
                ? "review:script" : "review:video";
        List<String> perms = rolePermissionMapper.listPermissionsByRole(role);
        if (!perms.contains(requiredPerm)) {
            log.warn("NO_PERMISSION [review-write] user={} role={} need={} targetType={}",
                    TenantContext.userId(), role, requiredPerm, review.getTargetType());
            throw ErrorCode.NO_PERMISSION.toException();
        }
    }

    private void assertNotTerminal(ReviewRow review) {
        if (TERMINAL_STATUS.contains(review.getStatus())) {
            throw ErrorCode.REVIEW_STATUS_NOT_ALLOWED.toException();
        }
    }

    private ReviewListItemDTO toListItem(ReviewRow row) {
        ReviewListItemDTO dto = new ReviewListItemDTO();
        dto.setId(row.getId());
        dto.setReviewId(row.getReviewId());
        dto.setTargetType(row.getTargetType());
        dto.setTargetId(row.getTargetId());
        dto.setTargetTitle(row.getTargetTitle());
        dto.setTargetVersion(row.getTargetVersion());
        dto.setSubmitterId(row.getSubmitterId());
        dto.setSubmitterName(row.getSubmitterName());
        dto.setReviewerId(row.getReviewerId());
        dto.setReviewerName(row.getReviewerName());
        dto.setUrgency(row.getUrgency());
        dto.setStatus(row.getStatus());
        dto.setVerdict(row.getVerdict());
        dto.setScore(row.getScore());
        dto.setTotalComments(row.getTotalComments());
        dto.setResolvedComments(row.getResolvedComments());
        dto.setNote(row.getNote());
        dto.setCreatedAt(row.getCreatedAt());
        dto.setUpdatedAt(row.getUpdatedAt());
        return dto;
    }

    private ReviewDetailDTO toDetailDTO(ReviewRow row) {
        ReviewDetailDTO dto = new ReviewDetailDTO();
        dto.setId(row.getId());
        dto.setReviewId(row.getReviewId());
        dto.setTargetType(row.getTargetType());
        dto.setTargetId(row.getTargetId());
        dto.setTargetTitle(row.getTargetTitle());
        dto.setTargetVersion(row.getTargetVersion());
        dto.setSubmitterId(row.getSubmitterId());
        dto.setSubmitterName(row.getSubmitterName());
        dto.setReviewerId(row.getReviewerId());
        dto.setReviewerName(row.getReviewerName());
        dto.setUrgency(row.getUrgency());
        dto.setStatus(row.getStatus());
        dto.setVerdict(row.getVerdict());
        dto.setSummary(row.getSummary());
        dto.setScore(row.getScore());
        dto.setNote(row.getNote());
        dto.setTotalComments(row.getTotalComments());
        dto.setResolvedComments(row.getResolvedComments());
        dto.setCreatedAt(row.getCreatedAt());
        dto.setUpdatedAt(row.getUpdatedAt());
        dto.setResolvedAt(row.getResolvedAt());
        return dto;
    }

    private ReviewCommentDTO toCommentDTO(ReviewCommentRow row) {
        ReviewCommentDTO dto = new ReviewCommentDTO();
        dto.setId(row.getId());
        dto.setReviewId(row.getReviewId());
        dto.setParentCommentId(row.getParentCommentId());
        dto.setShotIndex(row.getShotIndex());
        dto.setTimestampSeconds(row.getTimestampSeconds());
        dto.setSeverity(row.getSeverity());
        dto.setContent(row.getContent());
        dto.setMentionedUserIds(row.getMentionedUserIds() == null
                ? Collections.emptyList() : row.getMentionedUserIds());
        dto.setResolved(row.getResolved());
        dto.setResolvedAt(row.getResolvedAt());
        dto.setResolvedBy(row.getResolvedBy());
        dto.setAuthorId(row.getAuthorId());
        dto.setAuthorName(row.getAuthorName());
        dto.setCreatedAt(row.getCreatedAt());
        dto.setUpdatedAt(row.getUpdatedAt());
        return dto;
    }

    private Map<String, Object> wsEvent(String event, Long reviewId, Object data) {
        Map<String, Object> msg = new HashMap<>();
        msg.put("event", event);
        msg.put("reviewId", reviewId);
        msg.put("timestamp", OffsetDateTime.now(ZoneOffset.UTC).toString());
        msg.put("data", data);
        return msg;
    }

    private String generateReviewId() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        String ym = String.format("%04d-%02d", now.getYear(), now.getMonthValue());
        StringBuilder sb = new StringBuilder(5);
        for (int i = 0; i < 5; i++) {
            sb.append(HEX[RAND.nextInt(16)]);
        }
        return "REV-" + ym + "-" + sb;
    }
}
