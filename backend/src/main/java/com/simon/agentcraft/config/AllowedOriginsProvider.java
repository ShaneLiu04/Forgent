package com.simon.agentcraft.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/**
 * 统一的跨域来源白名单。
 *
 * <p>HTTP CORS 与 WebSocket 握手必须使用同一份来源列表，避免出现“HTTP 只允许同源、
 * WebSocket 却允许任意站点”的绕过路径。未显式配置时仅允许本地开发地址。</p>
 */
@Slf4j
@Component
public class AllowedOriginsProvider {

    private static final List<String> DEFAULT_ORIGINS = List.of(
            "http://localhost",
            "http://localhost:5173",
            "http://127.0.0.1:5173",
            "http://localhost:4173",
            "http://127.0.0.1:4173",
            "http://127.0.0.1"
    );

    private final List<String> allowedOrigins;

    public AllowedOriginsProvider(
            @Value("${agentcraft.security.cors-allowed-origins:${CORS_ALLOWED_ORIGINS:}}") String configured) {
        this.allowedOrigins = parse(configured);
    }

    public List<String> allowedOrigins() {
        return allowedOrigins;
    }

    /**
     * 浏览器请求必须携带 Origin；非浏览器客户端可以不带 Origin，但仍需通过 JWT/API Key 认证。
     */
    public boolean isAllowed(String origin) {
        if (origin == null || origin.isBlank()) {
            return true;
        }
        return allowedOrigins.contains(origin);
    }

    private List<String> parse(String configured) {
        if (configured == null || configured.isBlank()) {
            return DEFAULT_ORIGINS;
        }
        List<String> origins = Arrays.stream(configured.split(","))
                .map(String::trim)
                .map(s -> s.endsWith("/") ? s.substring(0, s.length() - 1) : s)
                .filter(s -> !s.isEmpty())
                .toList();
        if (origins.isEmpty()) {
            return DEFAULT_ORIGINS;
        }
        if (origins.contains("*")) {
            // 带凭据的 CORS/WebSocket 使用通配符等价于允许任意站点发起跨站请求，
            // 这会让 HttpOnly Cookie 失去 CSRF/CSWSH 防护意义，因此这里直接回退到本地白名单。
            log.warn("[AllowedOrigins] 检测到通配符 *，已忽略该配置并回退到本地开发白名单。"
                    + "请通过 CORS_ALLOWED_ORIGINS 配置明确的来源。");
            return DEFAULT_ORIGINS;
        }
        return origins;
    }
}
