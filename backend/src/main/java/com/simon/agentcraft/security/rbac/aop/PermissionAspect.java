package com.simon.agentcraft.security.rbac.aop;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.security.JwtAuthenticationFilter;
import com.simon.agentcraft.security.rbac.annotation.RequirePermission;
import com.simon.agentcraft.security.rbac.service.RbacService;
import com.simon.agentcraft.common.utils.JwtUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Objects;

/**
 * 权限控制 AOP 切面
 * 拦截 @RequirePermission 注解，进行资源级权限校验
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class PermissionAspect {

    private final RbacService rbacService;
    private final JwtUtils jwtUtils;

    @Around("@annotation(requirePermission)")
    public Object around(ProceedingJoinPoint point, RequirePermission requirePermission) throws Throwable {
        HttpServletRequest request = getCurrentRequest();
        if (request == null) {
            log.warn("权限校验失败：无法获取当前请求");
            return Result.error(ResultCode.FORBIDDEN);
        }

        Long userId = extractUserId(request);
        if (userId == null) {
            log.warn("权限校验失败：无法解析用户ID");
            return Result.error(ResultCode.UNAUTHORIZED);
        }

        String resourceType = requirePermission.resourceType();
        String action = requirePermission.action();
        String resourceId = requirePermission.resourceId();

        // 如果 resourceId 是 SpEL 表达式，需要解析；暂时支持空字符串表示通配
        if (!StringUtils.hasText(resourceId)) {
            resourceId = null;
        }

        boolean hasPermission = rbacService.hasPermission(userId, resourceType, resourceId, action);
        if (!hasPermission) {
            log.warn("用户[{}] 无权限访问资源类型[{}] 资源[{}] 动作[{}]",
                    userId, resourceType, resourceId, action);
            return Result.error(ResultCode.FORBIDDEN);
        }

        return point.proceed();
    }

    private HttpServletRequest getCurrentRequest() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return null;
        }
        return attributes.getRequest();
    }

    private Long extractUserId(HttpServletRequest request) {
        String token = extractToken(request);
        if (!StringUtils.hasText(token)) {
            return null;
        }
        try {
            return jwtUtils.getUserId(token);
        } catch (Exception e) {
            log.warn("Token解析用户ID失败: {}", e.getMessage());
            return null;
        }
    }

    private String extractToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        if (request.getCookies() != null) {
            for (var cookie : request.getCookies()) {
                if ("access_token".equals(cookie.getName()) && StringUtils.hasText(cookie.getValue())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }
}
