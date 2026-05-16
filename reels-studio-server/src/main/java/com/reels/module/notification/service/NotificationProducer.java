package com.reels.module.notification.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reels.module.notification.entity.NotificationPayload;
import com.reels.module.notification.entity.NotificationRow;
import com.reels.module.notification.mapper.NotificationMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Set;

/**
 * M1-017 通知系统 · 内部产生通知的服务 bean。
 *
 * 参数校验走 IllegalArgumentException(dev bug 语义,不是业务错)· 传播到全局
 * 异常处理器返 500001。
 *
 * 不标 @Transactional · 继承调用方事务(同 insert / commit / rollback),
 * 强一致性:通知失败时调用方业务也回滚,避免 "业务成功但通知丢失" 静默 bug。
 *
 * title 超长静默截断 200 字符(DB schema 限制);payload 序列化失败 fallback "{}".
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationProducer {

    private static final Set<String> VALID_TYPES = Set.of("review", "capture", "system", "mention");
    private static final int MAX_TITLE_LENGTH = 200;

    private final NotificationMapper mapper;
    private final ObjectMapper objectMapper;

    public Long send(Long orgId,
                     Long workspaceId,
                     Long userId,
                     String type,
                     String title,
                     String body,
                     String link,
                     String redirectUri,
                     NotificationPayload payload) {
        if (orgId == null || userId == null) {
            throw new IllegalArgumentException("NotificationProducer.send: orgId/userId required");
        }
        if (type == null || !VALID_TYPES.contains(type)) {
            throw new IllegalArgumentException("NotificationProducer.send: invalid type=" + type);
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("NotificationProducer.send: title required");
        }

        NotificationRow row = new NotificationRow();
        row.setOrgId(orgId);
        row.setWorkspaceId(workspaceId);
        row.setUserId(userId);
        row.setType(type);
        row.setTitle(title.length() > MAX_TITLE_LENGTH ? title.substring(0, MAX_TITLE_LENGTH) : title);
        row.setBody(body == null ? "" : body);
        row.setLink(link);
        row.setRedirectUri(redirectUri);
        row.setPayloadJson(serializePayload(payload));

        mapper.insert(row);
        log.info("[notification/producer] inserted id={} user={} type={} title={}",
                row.getId(), userId, type, row.getTitle());
        return row.getId();
    }

    private String serializePayload(NotificationPayload payload) {
        if (payload == null) return "{}";
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            log.error("[notification/producer] payload serialize failed, fallback to {}", "{}", e);
            return "{}";
        }
    }
}
