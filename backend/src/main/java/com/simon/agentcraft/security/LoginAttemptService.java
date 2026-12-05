package com.simon.agentcraft.security;

import com.simon.agentcraft.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * 登录失败次数限制。
 *
 * <p>按用户名和来源 IP 双维度计数，超过阈值后短期锁定，防止在线暴力破解。
 * Redis 不可用时放行并记录告警：登录限流属于纵深防御，不应让认证整体不可用。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoginAttemptService {

    private static final String USER_KEY_PREFIX = "auth:login:fail:user:";
    private static final String IP_KEY_PREFIX = "auth:login:fail:ip:";
    private static final int MAX_KEY_PART_LENGTH = 120;

    private final StringRedisTemplate redis;

    @Value("${agentcraft.security.login.max-attempts:5}")
    private int maxAttempts = 5;

    @Value("${agentcraft.security.login.lock-minutes:15}")
    private long lockMinutes = 15;

    public void checkAllowed(String username, String ip) {
        if (isBlocked(USER_KEY_PREFIX + normalize(username)) || isBlocked(IP_KEY_PREFIX + normalize(ip))) {
            throw new BusinessException(429, "登录失败次数过多，请 " + lockMinutes + " 分钟后再试");
        }
    }

    public void recordFailure(String username, String ip) {
        increment(USER_KEY_PREFIX + normalize(username));
        increment(IP_KEY_PREFIX + normalize(ip));
    }

    public void clear(String username, String ip) {
        try {
            redis.delete(USER_KEY_PREFIX + normalize(username));
            redis.delete(IP_KEY_PREFIX + normalize(ip));
        } catch (Exception e) {
            log.warn("[LoginAttempt] 清除失败计数失败: {}", e.getMessage());
        }
    }

    private boolean isBlocked(String key) {
        try {
            String value = redis.opsForValue().get(key);
            if (value == null) {
                return false;
            }
            return Long.parseLong(value) >= maxAttempts;
        } catch (Exception e) {
            log.warn("[LoginAttempt] 读取失败计数失败，放行本次登录: {}", e.getMessage());
            return false;
        }
    }

    private void increment(String key) {
        try {
            Long value = redis.opsForValue().increment(key);
            if (value != null && value == 1L) {
                redis.expire(key, lockMinutes, TimeUnit.MINUTES);
            }
        } catch (Exception e) {
            log.warn("[LoginAttempt] 写入失败计数失败: {}", e.getMessage());
        }
    }

    static String normalize(String value) {
        if (value == null) {
            return "unknown";
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return normalized.length() > MAX_KEY_PART_LENGTH
                ? normalized.substring(0, MAX_KEY_PART_LENGTH)
                : normalized;
    }
}
