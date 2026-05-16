package com.reels.config;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.List;

/**
 * CORS 白名单(Filter 层实现,短路 OPTIONS preflight)。
 *
 * <p>允许的 Origin pattern:</p>
 * <ul>
 *   <li>{@code http://localhost:*} / {@code http://127.0.0.1:*} · 前端 dev server + 本地调试</li>
 *   <li>{@code chrome-extension://*} · **EXT-MVP E5**(2026-04-11 追加)浏览器插件 popup / content
 *       script 跨源请求 {@code /api/v1/capture/url-import} 等采集端点。插件真实 extension id
 *       装包后才确定,所以必须用 wildcard;生产环境如果上架 Chrome Web Store,可改为具体 id 白名单收紧。</li>
 * </ul>
 *
 * <p><b>为什么用 Filter 而非 WebMvcConfigurer.addCorsMappings</b>:
 * WebMvcConfigurer 的 CorsRegistry 把 CORS 处理放在 HandlerMapping 层,但 Sa-Token 的
 * {@link cn.dev33.satoken.interceptor.SaInterceptor} 会对 OPTIONS preflight 跑 {@code StpUtil.checkLogin()}
 * 并抛 NotLogin → 500。使用 Spring 标准的 {@link CorsFilter} 注册为最高优先级 Filter,
 * 在 DispatcherServlet 前 fully short-circuit OPTIONS(直接写 CORS 头 + 204),
 * 任何 Interceptor 都不会被触发。</p>
 *
 * <p>鉴权:插件走 {@code Authorization: Bearer <satoken>} header(cookie 在 extension 跨源场景受限),
 * 已有 {@link BearerTokenFilter} 适配,Sa-Token 侧零改动。</p>
 */
// M1-013/E5 · 2026-04-11 · 改为 Filter 层 CorsFilter 短路 OPTIONS
// (原 WebMvcConfigurer.addCorsMappings 在 OPTIONS 时会触发 SaInterceptor 跑 checkLogin → 500)
@Configuration
public class CorsConfig {

    @Bean
    public FilterRegistrationBean<CorsFilter> corsFilter() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of(
                "http://localhost:*",
                "http://127.0.0.1:*",
                "http://81.70.220.235:*",
                "chrome-extension://*"  // EXT-MVP E5 · 2026-04-11
        ));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));  // 含 Authorization / satoken / Content-Type
        config.setExposedHeaders(List.of("satoken"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);

        FilterRegistrationBean<CorsFilter> bean = new FilterRegistrationBean<>(new CorsFilter(source));
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE);  // 最高优先级,先于 BearerTokenFilter / SaToken
        return bean;
    }
}
