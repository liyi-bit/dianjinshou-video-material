package com.reels.module.notification.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.reels.common.ErrorCode;
import com.reels.common.PageResult;
import com.reels.common.tenant.TenantContext;
import com.reels.module.notification.dto.MarkAllReadResult;
import com.reels.module.notification.dto.NotificationDTO;
import com.reels.module.notification.dto.NotificationQuery;
import com.reels.module.notification.dto.UnreadCountDTO;
import com.reels.module.notification.entity.NotificationPayload;
import com.reels.module.notification.entity.NotificationRow;
import com.reels.module.notification.mapper.NotificationMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * M1-017 通知系统 · 用户侧 CRUD 读。
 *
 * F5 守:markRead 在 service 层 validateScope(跨用户 / 跨 workspace 归并 404008)。
 * 组织级通知(workspace_id IS NULL)允许任何 workspace 下的 user 访问。
 * 幂等 markRead:SQL 层 WHERE read_at IS NULL + service 层 findById 双层保护。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final Set<String> VALID_TYPES = Set.of("review", "capture", "system", "mention");

    private final NotificationMapper mapper;
    private final ObjectMapper objectMapper;

    public PageResult<NotificationDTO> list(NotificationQuery q) {
        requireContext();
        Long userId = TenantContext.userId();
        Long wsId = TenantContext.workspaceId();

        int page = q.getPage() == null || q.getPage() < 1 ? 1 : q.getPage();
        int size = q.getSize() == null || q.getSize() < 1 ? 20 : Math.min(q.getSize(), 100);
        int offset = (page - 1) * size;

        String type = normalizeType(q.getType());
        Boolean unread = q.getUnread();
        OffsetDateTime since = OffsetDateTime.now().minusDays(7);

        List<NotificationRow> rows = mapper.listByQuery(userId, wsId, type, unread, offset, size, since);
        long total = mapper.countByQuery(userId, wsId, type, unread, since);

        List<NotificationDTO> items = rows.stream().map(this::toDTO).toList();
        return PageResult.of(items, total, page, size);
    }

    public UnreadCountDTO unreadCount() {
        requireContext();
        Long userId = TenantContext.userId();
        Long wsId = TenantContext.workspaceId();

        List<Map<String, Object>> rows = mapper.countUnreadByType(userId, wsId);
        UnreadCountDTO dto = new UnreadCountDTO();
        dto.setTotal(0L);
        dto.setReview(0L);
        dto.setCapture(0L);
        dto.setSystem(0L);
        dto.setMention(0L);

        for (Map<String, Object> r : rows) {
            String type = (String) r.get("type");
            long count = ((Number) r.get("cnt")).longValue();
            dto.setTotal(dto.getTotal() + count);
            switch (type) {
                case "review"  -> dto.setReview(count);
                case "capture" -> dto.setCapture(count);
                case "system"  -> dto.setSystem(count);
                case "mention" -> dto.setMention(count);
                default        -> log.warn("[notification] unknown type in counts: {}", type);
            }
        }
        return dto;
    }

    @Transactional
    public NotificationDTO markRead(Long id) {
        requireContext();
        Long userId = TenantContext.userId();
        Long wsId = TenantContext.workspaceId();

        NotificationRow row = mapper.findById(id);
        if (row == null) {
            throw ErrorCode.NOTIFICATION_NOT_FOUND.toException();
        }
        // F5 · 跨用户归并 404008
        if (!userId.equals(row.getUserId())) {
            throw ErrorCode.NOTIFICATION_NOT_FOUND.toException();
        }
        // F5 · 跨 workspace 归并 404008(组织级 workspace_id=NULL 允许)
        if (row.getWorkspaceId() != null && !row.getWorkspaceId().equals(wsId)) {
            throw ErrorCode.NOTIFICATION_NOT_FOUND.toException();
        }

        // 幂等:已读直接返回现状
        if (row.getReadAt() == null) {
            mapper.markRead(id, userId);
            row = mapper.findById(id);
        }
        return toDTO(row);
    }

    @Transactional
    public MarkAllReadResult markAllRead(String typeParam) {
        requireContext();
        Long userId = TenantContext.userId();
        Long wsId = TenantContext.workspaceId();

        String type = normalizeType(typeParam);
        int affected = mapper.markAllRead(userId, wsId, type);

        MarkAllReadResult r = new MarkAllReadResult();
        r.setAffected(affected);
        return r;
    }

    @Transactional
    public MarkAllReadResult clearAll(String typeParam) {
        requireContext();
        Long userId = TenantContext.userId();
        Long wsId = TenantContext.workspaceId();

        String type = normalizeType(typeParam);
        int affected = mapper.deleteAll(userId, wsId, type);

        MarkAllReadResult r = new MarkAllReadResult();
        r.setAffected(affected);
        return r;
    }

    // ---------- helpers ----------

    private void requireContext() {
        if (TenantContext.userId() == null) {
            throw ErrorCode.NOT_LOGIN.toException();
        }
        if (TenantContext.orgId() == null || TenantContext.workspaceId() == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
    }

    /** brainstorming Q3 b · 省略 / "all" 兜底 → null · 非法枚举 → 400001 */
    private String normalizeType(String type) {
        if (type == null || type.isBlank() || "all".equalsIgnoreCase(type)) {
            return null;
        }
        if (!VALID_TYPES.contains(type)) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        return type;
    }

    private NotificationDTO toDTO(NotificationRow row) {
        NotificationDTO dto = new NotificationDTO();
        dto.setId(row.getId());
        dto.setType(row.getType());
        dto.setTitle(row.getTitle());
        dto.setBody(row.getBody());
        dto.setLink(row.getLink());
        dto.setRedirectUri(row.getRedirectUri());
        dto.setReadAt(row.getReadAt());
        dto.setCreatedAt(row.getCreatedAt());

        String json = row.getPayloadJson();
        if (json != null && !json.isBlank() && !"{}".equals(json)) {
            try {
                dto.setPayload(objectMapper.readValue(json, NotificationPayload.class));
            } catch (Exception e) {
                log.warn("[notification] payload parse failed id={} err={}", row.getId(), e.getMessage());
            }
        }
        return dto;
    }
}
