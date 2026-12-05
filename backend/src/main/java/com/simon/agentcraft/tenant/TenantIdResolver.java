package com.simon.agentcraft.tenant;

import com.simon.agentcraft.common.utils.JwtUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 租户 ID 解析器
 * 支持从 HTTP Header、JWT Token、子域名解析租户 ID
 * 优先级：Header > JWT > 子域名 > 默认租户
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "agentcraft.tenant", name = "enabled", havingValue = "true", matchIfMissing = false)
public class TenantIdResolver {

    private final TenantConfig tenantConfig;
    private final JwtUtils jwtUtils;

    /**
     * 从请求中解析租户 ID
     */
    public String resolve(HttpServletRequest request) {
        // 1. 仅在可信部署中从 Header 解析；默认不信任客户端可伪造的租户头
        String tenantId = null;
        if (tenantConfig.isAllowHeader()) {
            String headerName = tenantConfig.getHeaderName();
            tenantId = request.getHeader(headerName);
            if (tenantId != null && !tenantId.isBlank()) {
                log.debug("[租户解析] 从 Header '{}' 解析到租户ID: {}", headerName, tenantId);
                return tenantId;
            }
        }

        // 2. 从 JWT Token 解析
        tenantId = resolveFromJwt(request);
        if (tenantId != null && !tenantId.isBlank()) {
            log.debug("[租户解析] 从 JWT Token 解析到租户ID: {}", tenantId);
            return tenantId;
        }

        // 3. 从子域名解析
        tenantId = resolveFromSubdomain(request);
        if (tenantId != null && !tenantId.isBlank()) {
            log.debug("[租户解析] 从子域名解析到租户ID: {}", tenantId);
            return tenantId;
        }

        // 4. 返回默认租户
        String defaultTenantId = tenantConfig.getDefaultTenantId();
        log.debug("[租户解析] 未解析到租户ID，使用默认租户: {}", defaultTenantId);
        return defaultTenantId;
    }

    /**
     * 从 JWT Token 解析租户ID
     */
    private String resolveFromJwt(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return null;
        }
        String token = authHeader.substring(7);
        try {
            if (jwtUtils.validateToken(token)) {
                var claims = jwtUtils.parseToken(token);
                Object tenantId = claims.get("tenant_id");
                if (tenantId != null) {
                    return tenantId.toString();
                }
            }
        } catch (Exception e) {
            log.warn("[租户解析] JWT Token 解析失败: {}", e.getMessage());
        }
        return null;
    }

    /**
     * 从子域名解析租户ID
     * 例如：tenant1.agentcraft.com -> tenant1
     */
    private String resolveFromSubdomain(HttpServletRequest request) {
        String serverName = request.getServerName();
        if (serverName == null || serverName.isBlank()) {
            return null;
        }
        // 假设主域名为 agentcraft.com，提取子域名
        String domain = tenantConfig.getDomain();
        if (domain != null && !domain.isBlank() && serverName.endsWith(domain)) {
            String subdomain = serverName.substring(0, serverName.length() - domain.length() - 1);
            if (!subdomain.isBlank() && !subdomain.equalsIgnoreCase("www")) {
                return subdomain;
            }
        }
        // 简单解析：若域名包含多个点，取第一个子域
        String[] parts = serverName.split("\\.");
        if (parts.length >= 3) {
            String subdomain = parts[0];
            if (!subdomain.equalsIgnoreCase("www")) {
                return subdomain;
            }
        }
        return null;
    }
}
