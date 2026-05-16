package com.reels.module.review.ws;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * M2-007 审核实时推送 · WebSocket Session Pool。
 *
 * reviewId → 订阅该 review 的 Session 集合(Spring WebSocketSession)。
 *
 * 广播语义:服务端单向 push,客户端不可发消息到此端点。
 * M3 协作状态感知(UX-09)复用本 pool · 仅在 Session attributes 上附加 user presence meta。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReviewWsSessionPool {

    private final ObjectMapper objectMapper;

    private final ConcurrentHashMap<Long, CopyOnWriteArraySet<WebSocketSession>> rooms = new ConcurrentHashMap<>();

    public void join(Long reviewId, WebSocketSession session) {
        rooms.computeIfAbsent(reviewId, k -> new CopyOnWriteArraySet<>()).add(session);
        log.info("[ws/review] join review={} session={} total={}",
                reviewId, session.getId(), rooms.get(reviewId).size());
    }

    public void leave(Long reviewId, WebSocketSession session) {
        Set<WebSocketSession> set = rooms.get(reviewId);
        if (set == null) return;
        set.remove(session);
        if (set.isEmpty()) {
            rooms.remove(reviewId);
        }
        log.info("[ws/review] leave review={} session={}", reviewId, session.getId());
    }

    public int roomSize(Long reviewId) {
        Set<WebSocketSession> set = rooms.get(reviewId);
        return set == null ? 0 : set.size();
    }

    public void broadcast(Long reviewId, Object payload) {
        Set<WebSocketSession> set = rooms.get(reviewId);
        if (set == null || set.isEmpty()) return;

        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            log.error("[ws/review] payload serialize failed review={}", reviewId, e);
            return;
        }

        TextMessage msg = new TextMessage(json);
        for (WebSocketSession s : set) {
            if (!s.isOpen()) {
                set.remove(s);
                continue;
            }
            try {
                synchronized (s) {
                    s.sendMessage(msg);
                }
            } catch (IOException e) {
                log.warn("[ws/review] sendText failed review={} session={} · removing",
                        reviewId, s.getId());
                set.remove(s);
                try { s.close(); } catch (IOException ignored) {}
            }
        }
    }
}
