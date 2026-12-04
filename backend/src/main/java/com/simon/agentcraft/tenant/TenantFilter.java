package com.simon.agentcraft.tenant;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 租户过滤器
 * 在请求进入时解析并设置租户ID，在请求结束时清理 ThreadLocal
 * 顺序：在 JWT 过滤器之后执行（@Order(Ordered.HIGHEST_PRECEDENCE + 100)）
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
@ConditionalOnProperty(prefix = "agentcraft.tenant", name = "enabled", havingValue = "true", matchIfMissing = false)
public class TenantFilter implements Filter {

    private final TenantIdResolver tenantIdResolver;

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        try {
            // 解析并设置租户ID
            String tenantId = tenantIdResolver.resolve(httpRequest);
            if (tenantId != null && !tenantId.isBlank()) {
                TenantContext.setCurrentTenantId(tenantId);
            }
            log.debug("[租户过滤器] 请求路径: {}, 租户ID: {}", httpRequest.getRequestURI(), tenantId);
            chain.doFilter(request, response);
        } finally {
            // 请求结束后清理 ThreadLocal，防止线程复用导致污染
            TenantContext.clear();
            log.debug("[租户过滤器] 请求结束，清除租户上下文");
        }
    }
}
