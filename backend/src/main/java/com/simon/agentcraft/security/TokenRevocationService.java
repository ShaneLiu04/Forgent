package com.simon.agentcraft.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/**
 * JWT 吊销服务
 *
 * <p>两种机制：</p>
 * <ul>
 *   <li>按 jti 吊销单个令牌（退出登录），TTL 与令牌剩余有效期一致；</li>
 *   <li>按用户设置"生效起点"（修改/重置密码、禁用、改角色），签发时间早于该点的令牌全部失效。</li>
 * </ul>
 * <p>Redis 不可用时放行并记录告警：吊销属于纵深防御，不应让认证整体不可用。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TokenRevocationService {

    static final String REVOKED_PREFIX = "auth:revoked:";
    static final String VALID_AFTER_PREFIX = "auth:valid-after:";
    private static final Duration VALID_AFTER_TTL = Duration.ofDays(30);

    private final StringRedisTemplate redis;

    @Value("${agentcraft.security.token-revocation.enabled:true}")
    private boolean enabled = true;

    public void revoke(String jti, Date expiresAt) {
        if (!enabled || jti == null || expiresAt == null) {
            return;
        }
        long ttlMs = expiresAt.getTime() - System.currentTimeMillis();
        if (ttlMs <= 0) {
            return;
        }
        try {
            redis.opsForValue().set(REVOKED_PREFIX + jti, "1", Duration.ofMillis(ttlMs));
        } catch (Exception e) {
            log.warn("[TokenRevocation] 写入吊销记录失败: {}", e.getMessage());
        }
    }

    public void revokeAllForUser(Long userId) {
        if (!enabled || userId == null) {
            return;
        }
        try {
            redis.opsForValue().set(VALID_AFTER_PREFIX + userId,
                    String.valueOf(Instant.now().getEpochSecond()), VALID_AFTER_TTL);
        } catch (Exception e) {
            log.warn("[TokenRevocation] 写入用户令牌生效起点失败: userId={}, err={}", userId, e.getMessage());
        }
    }

    public boolean isRevoked(String jti, Long userId, Date issuedAt) {
        if (!enabled) {
            return false;
        }
        try {
            if (jti != null && Boolean.TRUE.equals(redis.hasKey(REVOKED_PREFIX + jti))) {
                return true;
            }
            if (userId != null && issuedAt != null) {
                String validAfter = redis.opsForValue().get(VALID_AFTER_PREFIX + userId);
                // JWT 的 iat 精度为秒，同一秒内签发的新令牌视为有效
                return validAfter != null && issuedAt.toInstant().getEpochSecond() < Long.parseLong(validAfter);
            }
        } catch (Exception e) {
            log.warn("[TokenRevocation] 查询吊销状态失败，按未吊销处理: {}", e.getMessage());
        }
        return false;
    }
}
