package com.simon.agentcraft.security;

import com.simon.agentcraft.common.utils.JwtUtils;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * JWT 认证过滤器
 *
 * <p>支持从 Authorization Header 或 HttpOnly Cookie 读取 access_token。</p>
 * <p>权限只取自数据库中的当前用户，令牌里的角色声明不再参与授权，
 * 避免被降权的管理员在令牌过期前继续持有 ROLE_ADMIN。</p>
 */
@Slf4j
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String COOKIE_NAME = "access_token";

    private final JwtUtils jwtUtils;
    private final UserDetailsService userDetailsService;
    private final TokenRevocationService revocationService;

    @Autowired
    public JwtAuthenticationFilter(JwtUtils jwtUtils,
                                   @Qualifier("userDetailsServiceImpl") UserDetailsService userDetailsService,
                                   @Autowired(required = false) TokenRevocationService revocationService) {
        this.jwtUtils = jwtUtils;
        this.userDetailsService = userDetailsService;
        this.revocationService = revocationService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = extractToken(request);
        if (StringUtils.hasText(token) && SecurityContextHolder.getContext().getAuthentication() == null) {
            authenticateByToken(token);
        }
        filterChain.doFilter(request, response);
    }

    private void authenticateByToken(String token) {
        try {
            Claims claims = jwtUtils.parseToken(token);
            Long userId = claims.get("userId") != null ? Long.valueOf(claims.get("userId").toString()) : null;
            if (revocationService != null
                    && revocationService.isRevoked(claims.getId(), userId, claims.getIssuedAt())) {
                log.debug("JWT 已吊销: jti={}", claims.getId());
                return;
            }

            UserDetails userDetails = userDetailsService.loadUserByUsername(claims.getSubject());
            if (!userDetails.isEnabled() || !userDetails.isAccountNonLocked()) {
                return;
            }
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
            String ssoProvider = claims.get("ssoProvider", String.class);
            if (StringUtils.hasText(ssoProvider)) {
                authentication.setDetails("ssoProvider=" + ssoProvider);
            }
            SecurityContextHolder.getContextHolderStrategy()
                    .setDeferredContext(() -> new SecurityContextImpl(authentication));
        } catch (Exception e) {
            log.debug("JWT 认证失败: {}", e.getMessage());
        }
    }

    public static String extractToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if (COOKIE_NAME.equals(cookie.getName()) && StringUtils.hasText(cookie.getValue())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }
}
