package com.simon.agentcraft.billing.service;

import com.simon.agentcraft.billing.BillingConfig;
import com.simon.agentcraft.billing.entity.Subscription;
import com.simon.agentcraft.billing.enums.BillingPlan;
import com.simon.agentcraft.billing.mapper.BillingEventMapper;
import com.simon.agentcraft.billing.mapper.SubscriptionMapper;
import com.simon.agentcraft.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

/**
 * 配额服务
 * 使用 Redis 计数器实时更新使用量，定时同步到 MySQL
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QuotaService {

    private final BillingConfig billingConfig;
    private final SubscriptionMapper subscriptionMapper;
    private final BillingEventMapper billingEventMapper;
    private final StringRedisTemplate redisTemplate;

    private static final String REDIS_KEY_PREFIX = "billing:usage:";
    private static final String REDIS_TOKEN_KEY = "token";
    private static final long REDIS_TTL_DAYS = 32; // 保留一个月

    /**
     * 获取剩余 Token 配额
     *
     * @param userId 用户ID
     * @return 剩余 Token 数，-1 表示无限制
     */
    public long getRemainingTokens(Long userId) {
        if (!billingConfig.isEnabled()) {
            return -1;
        }
        Subscription sub = subscriptionMapper.selectActiveByUserId(userId);
        if (sub == null) {
            // 无订阅则使用默认 FREE 计划配额
            return BillingPlan.FREE.getTokenQuota();
        }
        long quota = sub.getTokenQuota() != null ? sub.getTokenQuota() : 0;
        long used = getUsedTokens(userId);
        return Math.max(0, quota - used);
    }

    /**
     * 获取剩余座位数
     *
     * @param tenantId 租户ID
     * @return 剩余座位数
     */
    public int getRemainingSeats(String tenantId) {
        if (!billingConfig.isEnabled()) {
            return Integer.MAX_VALUE;
        }
        String tid = (tenantId != null) ? tenantId : TenantContext.getCurrentTenantId();
        // 统计租户下有效订阅占用座位数
        Long activeCount = subscriptionMapper.countActiveByTenantId(tid);
        // 获取租户主订阅的座位数限制
        int totalSeats = getTotalSeats(tid);
        return Math.max(0, totalSeats - activeCount.intValue());
    }

    /**
     * 增加使用量
     *
     * @param userId  用户ID
     * @param feature 功能类型（token/rag_query/knowledge_upload 等）
     * @param count   增加数量
     */
    public void incrementUsage(Long userId, String feature, long count) {
        if (!billingConfig.isEnabled()) {
            return;
        }
        String redisKey = buildRedisKey(userId, feature);
        redisTemplate.opsForValue().increment(redisKey, count);
        redisTemplate.expire(redisKey, REDIS_TTL_DAYS, TimeUnit.DAYS);
        log.debug("[配额服务] 增加使用量: user={}, feature={}, count={}", userId, feature, count);
    }

    /**
     * 检查配额是否超限
     *
     * @param userId   用户ID
     * @param tenantId 租户ID
     * @return true 表示已超限
     */
    public boolean checkQuota(Long userId, String tenantId) {
        if (!billingConfig.isEnabled()) {
            return false;
        }
        Subscription sub = subscriptionMapper.selectActiveByUserId(userId);
        if (sub == null) {
            // 未订阅用户，使用 FREE 计划配额
            long used = getUsedTokens(userId);
            return used >= BillingPlan.FREE.getTokenQuota();
        }
        long quota = sub.getTokenQuota() != null ? sub.getTokenQuota() : 0;
        long used = getUsedTokens(userId);
        boolean exceeded = used >= quota;
        if (exceeded) {
            log.warn("[配额服务] 用户 {} 配额已超限: {}/{} tokens", userId, used, quota);
        }
        return exceeded;
    }

    /**
     * 获取已使用 Token 数（Redis 优先）
     */
    private long getUsedTokens(Long userId) {
        String redisKey = buildRedisKey(userId, REDIS_TOKEN_KEY);
        String value = redisTemplate.opsForValue().get(redisKey);
        if (value != null) {
            try {
                return Long.parseLong(value);
            } catch (NumberFormatException e) {
                log.warn("[配额服务] Redis 使用量解析失败: {}", value);
            }
        }
        // 回退到数据库统计
        Long dbTokens = billingEventMapper.sumTodayTokensByUserId(userId);
        return dbTokens != null ? dbTokens : 0;
    }

    /**
     * 获取租户总座位数
     */
    private int getTotalSeats(String tenantId) {
        // 简化实现：取租户下第一个活跃订阅的座位数作为总限制
        // 实际业务中可能需要一个独立的租户配置表
        return BillingPlan.FREE.getSeatCount(); // 默认
    }

    /**
     * 构建 Redis Key
     */
    private String buildRedisKey(Long userId, String feature) {
        String month = LocalDate.now().toString().substring(0, 7); // yyyy-MM
        return REDIS_KEY_PREFIX + userId + ":" + feature + ":" + month;
    }
}
