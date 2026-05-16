package com.reels.module.review.ws;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * M2-007 原生 WebSocket 配置。
 * 注册 ReviewWsHandler 到 /ws/reviews/{reviewId} · 允许所有 origin(CORS · 开发期)。
 * URL path variable 通过 URI path segment 解析(handshake handler 从 uri 提取 reviewId)。
 */
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

    private final ReviewWsHandler reviewWsHandler;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(reviewWsHandler, "/ws/reviews/*")
                .setAllowedOriginPatterns("*");
    }
}
