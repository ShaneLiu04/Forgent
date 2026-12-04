package com.simon.agentcraft.masking;

import com.simon.agentcraft.common.utils.JwtUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.List;

/**
 * 脱敏拦截器
 * Spring MVC 拦截器，用于在每个请求开始时从 JWT 中提取用户角色
 * 并设置到 MaskingContext 中，请求结束时清除上下文
 *
 * <p>此拦截器需要在 SecurityConfig 和 WebMvcConfig 中注册。</p>
 * <p>提取逻辑：先从 Spring Security 上下文中获取认证信息，
 * 如果失败则从请求头中提取 JWT Token 解析角色。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MaskingInterceptor implements HandlerInterceptor {

    private final JwtUtils jwtUtils;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        try {
            String role = extractRoleFromRequest(request);
            if (role != null && !role.isEmpty()) {
                MaskingContext.setCurrentRole(role);
                log.debug("脱敏拦截器设置角色: {} (URI: {})", role, request.getRequestURI());
            } else {
                log.debug("脱敏拦截器未识别到角色 (URI: {})", request.getRequestURI());
            }
        } catch (Exception e) {
            log.warn("脱敏拦截器提取角色失败: {}", e.getMessage());
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 请求结束后清除 ThreadLocal，防止内存泄漏
        MaskingContext.clear();
    }

    /**
     * 从请求中提取用户角色
     * 优先从 Spring Security 上下文获取，其次从 JWT Token 解析
     */
    private String extractRoleFromRequest(HttpServletRequest request) {
        // 1. 优先从 Spring Security 上下文获取
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()) {
            // 提取最高权限角色（通常 ADMIN 权限最高）
            List<String> roles = authentication.getAuthorities().stream()
                    .map(a -> a.getAuthority().replace("ROLE_", ""))
                    .toList();

            if (!roles.isEmpty()) {
                // 如果包含 ADMIN，优先返回 ADMIN
                if (roles.contains("ADMIN")) {
                    return "ADMIN";
                }
                // 否则返回第一个角色
                return roles.get(0);
            }
        }

        // 2. 从请求头 JWT 中解析
        String token = extractToken(request);
        if (token != null && jwtUtils.validateToken(token)) {
            List<String> roles = jwtUtils.getRoles(token);
            if (roles != null && !roles.isEmpty()) {
                if (roles.contains("ADMIN")) {
                    return "ADMIN";
                }
                return roles.get(0);
            }
            // 兼容旧版单角色
            String role = jwtUtils.getRole(token);
            if (role != null) {
                return role;
            }
        }

        return null;
    }

    /**
     * 从请求头中提取 JWT Token
     */
    private String extractToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        if (request.getCookies() != null) {
            for (jakarta.servlet.http.Cookie cookie : request.getCookies()) {
                if ("access_token".equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }
}
