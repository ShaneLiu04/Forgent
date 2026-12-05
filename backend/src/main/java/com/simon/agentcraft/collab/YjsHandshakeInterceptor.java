package com.simon.agentcraft.collab;

import com.simon.agentcraft.collab.config.CollabProperties;
import com.simon.agentcraft.common.utils.JwtUtils;
import com.simon.agentcraft.config.AllowedOriginsProvider;
import com.simon.agentcraft.entity.KbKnowledgeBase;
import com.simon.agentcraft.mapper.KbKnowledgeBaseMapper;
import com.simon.agentcraft.security.JwtAuthenticationFilter;
import com.simon.agentcraft.security.TokenRevocationService;
import io.jsonwebtoken.Claims;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Date;
import java.util.Map;

/**
 * Yjs 协作 WebSocket 握手认证。
 *
 * <p>协作连接复用登录 Cookie（access_token）或 Authorization Header，禁止在 URL 中传 Token；
 * 同时校验 Origin、知识库是否存在、账号是否启用以及 Token 是否被吊销。消息体中的 userId/kbId
 * 不再作为可信来源，实际身份只来自本拦截器写入的会话属性。</p>
 */
@Slf4j
@Component
public class YjsHandshakeInterceptor implements HandshakeInterceptor {

    private final JwtUtils jwtUtils;
    private final UserDetailsService userDetailsService;
    private final TokenRevocationService revocationService;
    private final KbKnowledgeBaseMapper kbKnowledgeBaseMapper;
    private final AllowedOriginsProvider allowedOriginsProvider;
    private final CollabProperties collabProperties;

    public YjsHandshakeInterceptor(JwtUtils jwtUtils,
                                   @Qualifier("userDetailsServiceImpl") UserDetailsService userDetailsService,
                                   TokenRevocationService revocationService,
                                   KbKnowledgeBaseMapper kbKnowledgeBaseMapper,
                                   AllowedOriginsProvider allowedOriginsProvider,
                                   CollabProperties collabProperties) {
        this.jwtUtils = jwtUtils;
        this.userDetailsService = userDetailsService;
        this.revocationService = revocationService;
        this.kbKnowledgeBaseMapper = kbKnowledgeBaseMapper;
        this.allowedOriginsProvider = allowedOriginsProvider;
        this.collabProperties = collabProperties;
    }

    @Override
    public boolean beforeHandshake(org.springframework.http.server.ServerHttpRequest request,
                                   org.springframework.http.server.ServerHttpResponse response,
                                   org.springframework.web.socket.WebSocketHandler wsHandler,
                                   Map<String, Object> attributes) {
        if (!collabProperties.isEnabled()) {
            response.setStatusCode(HttpStatus.FORBIDDEN);
            return false;
        }

        String origin = request.getHeaders().getOrigin();
        if (!allowedOriginsProvider.isAllowed(origin)) {
            log.warn("[YjsHandshake] 拒绝非白名单 Origin: {} path={}", origin, request.getURI().getPath());
            response.setStatusCode(HttpStatus.FORBIDDEN);
            return false;
        }

        String token = extractToken(request.getHeaders());
        if (!StringUtils.hasText(token)) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }

        try {
            Claims claims = jwtUtils.parseToken(token);
            Long userId = claims.get("userId") == null ? null : Long.valueOf(claims.get("userId").toString());
            String username = claims.getSubject();
            if (userId == null || !StringUtils.hasText(username)) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }

            Date issuedAt = claims.getIssuedAt();
            if (revocationService.isRevoked(claims.getId(), userId, issuedAt)) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }

            UserDetails userDetails = userDetailsService.loadUserByUsername(username);
            if (!userDetails.isEnabled() || !userDetails.isAccountNonLocked()) {
                response.setStatusCode(HttpStatus.FORBIDDEN);
                return false;
            }

            String kbId = extractKbId(request.getURI().getPath());
            if (kbId == null) {
                response.setStatusCode(HttpStatus.BAD_REQUEST);
                return false;
            }
            KbKnowledgeBase kb = kbKnowledgeBaseMapper.selectById(Long.valueOf(kbId));
            if (kb == null || (kb.getDeleted() != null && kb.getDeleted() == 1)) {
                response.setStatusCode(HttpStatus.NOT_FOUND);
                return false;
            }

            attributes.put("userId", String.valueOf(userId));
            attributes.put("username", username);
            attributes.put("kbId", kbId);
            return true;
        } catch (Exception e) {
            log.debug("[YjsHandshake] 认证失败: path={}, err={}", request.getURI().getPath(), e.getMessage());
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
    }

    @Override
    public void afterHandshake(org.springframework.http.server.ServerHttpRequest request,
                               org.springframework.http.server.ServerHttpResponse response,
                               org.springframework.web.socket.WebSocketHandler wsHandler,
                               Exception exception) {
        // 无需处理
    }

    static String extractToken(HttpHeaders headers) {
        String authorization = headers.getFirst(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(authorization) && authorization.startsWith("Bearer ")) {
            return authorization.substring(7).trim();
        }
        String cookieHeader = headers.getFirst(HttpHeaders.COOKIE);
        if (!StringUtils.hasText(cookieHeader)) {
            return null;
        }
        for (String part : cookieHeader.split(";")) {
            String cookie = part.trim();
            int separator = cookie.indexOf('=');
            if (separator > 0 && JwtAuthenticationFilter.COOKIE_NAME.equals(cookie.substring(0, separator))) {
                return cookie.substring(separator + 1);
            }
        }
        return null;
    }

    static String extractKbId(String path) {
        if (!StringUtils.hasText(path)) {
            return null;
        }
        String normalized = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        int slash = normalized.lastIndexOf('/');
        if (slash < 0 || slash == normalized.length() - 1) {
            return null;
        }
        String kbId = normalized.substring(slash + 1);
        return kbId.chars().allMatch(Character::isDigit) ? kbId : null;
    }
}
