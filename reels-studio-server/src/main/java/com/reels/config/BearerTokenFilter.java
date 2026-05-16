package com.reels.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;

/**
 * 让 Sa-Token 同时接受 {@code Authorization: Bearer <token>}(前端 axios 惯例)与
 * {@code satoken: <token>}(Sa-Token 默认)两种鉴权头。
 *
 * <p>Why filter: Sa-Token 通过 {@code request.getHeader("satoken")} 读 token,
 * 这里包一层 HttpServletRequestWrapper,在 satoken 头缺失时从 Authorization 头
 * 剥离 Bearer 前缀后回填,Sa-Token 侧无需改动。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class BearerTokenFilter extends OncePerRequestFilter {

    private static final String SA_TOKEN_HEADER = "satoken";
    private static final String AUTH_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String existing = request.getHeader(SA_TOKEN_HEADER);
        String auth = request.getHeader(AUTH_HEADER);
        if ((existing == null || existing.isEmpty())
                && auth != null
                && auth.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())
                && auth.length() > BEARER_PREFIX.length()) {
            String token = auth.substring(BEARER_PREFIX.length()).trim();
            chain.doFilter(new SaTokenHeaderWrapper(request, token), response);
            return;
        }
        chain.doFilter(request, response);
    }

    private static final class SaTokenHeaderWrapper extends HttpServletRequestWrapper {
        private final String injectedToken;

        SaTokenHeaderWrapper(HttpServletRequest request, String injectedToken) {
            super(request);
            this.injectedToken = injectedToken;
        }

        @Override
        public String getHeader(String name) {
            if (SA_TOKEN_HEADER.equalsIgnoreCase(name)) {
                return injectedToken;
            }
            return super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            if (SA_TOKEN_HEADER.equalsIgnoreCase(name)) {
                return Collections.enumeration(Collections.singletonList(injectedToken));
            }
            return super.getHeaders(name);
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            Set<String> names = new HashSet<>();
            Enumeration<String> original = super.getHeaderNames();
            while (original.hasMoreElements()) {
                names.add(original.nextElement());
            }
            names.add(SA_TOKEN_HEADER);
            return Collections.enumeration(names);
        }
    }
}
