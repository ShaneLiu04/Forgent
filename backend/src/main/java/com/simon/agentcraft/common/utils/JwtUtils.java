package com.simon.agentcraft.common.utils;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * JWT 工具类
 */
@Slf4j
@Component
public class JwtUtils {

    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.expiration}")
    private Long expiration;

    /** 仓库模板与文档中出现过的占位密钥，满足长度但人尽皆知 */
    private static final List<String> KNOWN_PLACEHOLDERS = List.of(
            "change-me", "changeme", "your-random-string", "your-secret", "random-string-with-at-least");

    @PostConstruct
    public void validateSecret() {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException(
                    "JWT 签名密钥长度必须 >= 32 字节。请通过环境变量 JWT_SECRET 设置强密钥，" +
                    "生产环境建议使用 openssl rand -base64 32 生成。");
        }
        String lower = secret.toLowerCase(Locale.ROOT);
        for (String placeholder : KNOWN_PLACEHOLDERS) {
            if (lower.contains(placeholder)) {
                throw new IllegalStateException(
                        "JWT_SECRET 仍是模板占位值（包含 '" + placeholder + "'），任何人都能伪造令牌。" +
                        "请使用 openssl rand -base64 48 生成随机密钥。");
            }
        }
        if (secret.chars().distinct().count() < 10) {
            throw new IllegalStateException("JWT_SECRET 熵过低（不同字符少于 10 个），请使用随机生成的密钥。");
        }
    }

    public long getExpirationMs() {
        return expiration;
    }

    private SecretKey getSigningKey() {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    /**
     * 生成 Token（支持多角色和 SSO provider）
     */
    public String generateToken(Long userId, String username, String role, String... extraRoles) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", userId);
        claims.put("username", username);
        claims.put("role", role);
        if (extraRoles != null && extraRoles.length > 0) {
            List<String> roles = new ArrayList<>(Arrays.asList(extraRoles));
            claims.put("roles", roles);
        }

        return Jwts.builder()
                .claims(claims)
                .id(UUID.randomUUID().toString())
                .subject(username)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expiration))
                .signWith(getSigningKey())
                .compact();
    }

    /**
     * 生成 Token（含 SSO provider 信息）
     */
    public String generateSsoToken(Long userId, String username, String role, String ssoProvider) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", userId);
        claims.put("username", username);
        claims.put("role", role);
        claims.put("ssoProvider", ssoProvider);

        return Jwts.builder()
                .claims(claims)
                .id(UUID.randomUUID().toString())
                .subject(username)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expiration))
                .signWith(getSigningKey())
                .compact();
    }

    /**
     * 从 Token 获取 SSO 提供商
     */
    public String getSsoProvider(String token) {
        try {
            Claims claims = parseToken(token);
            return claims.get("ssoProvider", String.class);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 从 Token 获取角色列表
     */
    @SuppressWarnings("unchecked")
    public List<String> getRoles(String token) {
        try {
            Claims claims = parseToken(token);
            List<String> roles = claims.get("roles", List.class);
            if (roles != null && !roles.isEmpty()) {
                return roles;
            }
            // 兼容旧版单角色
            String role = claims.get("role", String.class);
            if (role != null) {
                return List.of(role);
            }
            return List.of();
        } catch (Exception e) {
            return List.of();
        }
    }

    /**
     * 解析 Token
     */
    public Claims parseToken(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * 从 Token 获取用户ID
     */
    public Long getUserId(String token) {
        Claims claims = parseToken(token);
        return Long.valueOf(claims.get("userId").toString());
    }

    /**
     * 从 Token 获取用户名
     */
    public String getUsername(String token) {
        return parseToken(token).getSubject();
    }

    /**
     * 从 Token 获取角色
     */
    public String getRole(String token) {
        Claims claims = parseToken(token);
        return claims.get("role", String.class);
    }

    /**
     * 校验 Token 是否有效
     */
    public boolean validateToken(String token) {
        try {
            parseToken(token);
            return true;
        } catch (ExpiredJwtException e) {
            log.warn("Token已过期");
        } catch (JwtException e) {
            log.warn("Token无效: {}", e.getMessage());
        }
        return false;
    }

    /**
     * 判断 Token 是否过期或无效
     */
    public boolean isTokenExpired(String token) {
        try {
            Date expiration = parseToken(token).getExpiration();
            return expiration.before(new Date());
        } catch (ExpiredJwtException e) {
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("Token 解析失败，视为已过期: {}", e.getMessage());
            return true;
        }
    }
}
