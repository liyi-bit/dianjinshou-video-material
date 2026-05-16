package com.reels.module.review.ws;

import cn.dev33.satoken.stp.StpUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.net.URI;

/**
 * M2-007 审核实时推送 · WebSocket 连接入口。
 *
 * URL: ws://host/ws/reviews/{reviewId}?token={saToken}
 *
 * 握手流程:
 *   1. afterConnectionEstablished 取 URI 解析 reviewId
 *   2. 取 query param token,StpUtil.getLoginIdByToken 验证
 *   3. 失败 close(4001 "unauthorized")
 *   4. 成功 pool.join(reviewId, session)
 *
 * 客户端→服务端消息 ignored(服务端单向 push)。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReviewWsHandler extends TextWebSocketHandler {

    private final ReviewWsSessionPool pool;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        URI uri = session.getUri();
        if (uri == null) {
            session.close(new CloseStatus(4000, "invalid uri"));
            return;
        }

        Long reviewId = extractReviewId(uri.getPath());
        if (reviewId == null) {
            session.close(new CloseStatus(4000, "invalid path"));
            return;
        }

        String token = extractToken(uri.getQuery());
        if (token == null || token.isBlank()) {
            session.close(new CloseStatus(4001, "missing token"));
            return;
        }

        Object loginId;
        try {
            loginId = StpUtil.getLoginIdByToken(token);
        } catch (Exception e) {
            log.warn("[ws/review] token validation failed: {}", e.getMessage());
            session.close(new CloseStatus(4001, "invalid token"));
            return;
        }
        if (loginId == null) {
            session.close(new CloseStatus(4001, "unauthorized"));
            return;
        }

        session.getAttributes().put("reviewId", reviewId);
        session.getAttributes().put("userId", Long.valueOf(loginId.toString()));
        pool.join(reviewId, session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Object rid = session.getAttributes().get("reviewId");
        if (rid instanceof Long reviewId) {
            pool.leave(reviewId, session);
        }
    }

    private static Long extractReviewId(String path) {
        // path pattern: /ws/reviews/{id}
        if (path == null) return null;
        int idx = path.lastIndexOf('/');
        if (idx < 0 || idx == path.length() - 1) return null;
        String seg = path.substring(idx + 1);
        try {
            return Long.parseLong(seg);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String extractToken(String query) {
        if (query == null) return null;
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && "token".equals(pair.substring(0, eq))) {
                return pair.substring(eq + 1);
            }
        }
        return null;
    }
}
