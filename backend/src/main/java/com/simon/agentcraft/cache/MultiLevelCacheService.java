package com.simon.agentcraft.cache;

import com.github.benmanes.caffeine.cache.Cache;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * 三级缓存服务：L1 Caffeine + L2 Redis + L3 DB
 *
 * <p>采用 Cache-Aside 模式：
 * <ul>
 *   <li>写操作：先更新 DB，再删除缓存（由调用方保证）</li>
 *   <li>读操作：L1 → L2 → DB，命中后回填上层缓存</li>
 * </ul>
 *
 * <p>缓存穿透防护：
 * <ul>
 *   <li>布隆过滤器（简单 Redis bitmap 实现，2 个哈希函数）</li>
 *   <li>空值缓存（5 分钟 TTL，防止恶意空查询打到 DB）</li>
 *   <li>异步加载（非关键路径的缓存预热）</li>
 * </ul>
 *
 * <p>缓存一致性：
 * <ul>
 *   <li>分布式锁（基于 Redis SETNX，防止并发更新导致缓存不一致）</li>
 *   <li>双重检查（获取锁后再次检查 L2，避免重复加载）</li>
 * </ul>
 *
 * @author AgentCraft-Claw
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MultiLevelCacheService {

    private final Cache<String, Object> caffeineCache;
    private final RedisTemplate<String, Object> redisTemplate;
    private final StringRedisTemplate stringRedisTemplate;

    /** 分布式锁前缀 */
    private static final String LOCK_PREFIX = "cache:lock:";
    /** 空值缓存前缀 */
    private static final String NULL_PREFIX = "cache:null:";
    /** 空值占位符 */
    private static final String NULL_VALUE = "NULL_VALUE";
    /** 布隆过滤器 Redis key */
    private static final String BLOOM_FILTER_KEY = "cache:bloom_filter";
    /** 布隆过滤器 bit 数组大小（简单实现，2^20 = 1,048,576 bits） */
    private static final int BLOOM_FILTER_SIZE = 1 << 20;
    /** 空值缓存 TTL：5 分钟 */
    private static final long NULL_TTL_SECONDS = 300;
    /** 默认 L2 TTL：1 小时 */
    private static final long DEFAULT_L2_TTL_SECONDS = 3600;
    /** 分布式锁默认超时：10 秒 */
    private static final int LOCK_EXPIRE_SECONDS = 10;
    /** 获取锁失败后的重试等待时间：50 毫秒 */
    private static final long LOCK_RETRY_MILLIS = 50;

    /** 异步加载线程池（有界队列，禁止直接使用 Executors.newCachedThreadPool()） */
    private final ThreadPoolExecutor asyncExecutor = new ThreadPoolExecutor(
            2,
            8,
            60L,
            TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(100),
            new ThreadFactory() {
                private final AtomicInteger counter = new AtomicInteger(0);

                @Override
                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "cache-async-" + counter.incrementAndGet());
                    t.setDaemon(true);
                    return t;
                }
            },
            new ThreadPoolExecutor.CallerRunsPolicy()
    );

    // ======================== 公开 API ========================

    /**
     * 三级缓存读取（泛型）
     *
     * <p>读取顺序：L1 Caffeine → L2 Redis → 布隆过滤器检查 → 空值缓存检查 → DB 加载
     *
     * @param key      缓存 key
     * @param type     目标类型
     * @param dbLoader DB 加载器（L3 未命中时调用）
     * @param <T>      返回值类型
     * @return 缓存值或 DB 加载值，DB 也为空则返回 null
     */
    public <T> T get(String key, Class<T> type, Supplier<T> dbLoader) {
        return get(key, type, dbLoader, DEFAULT_L2_TTL_SECONDS);
    }

    /**
     * 三级缓存读取（泛型，指定 L2 TTL）
     *
     * @param key           缓存 key
     * @param type          目标类型
     * @param dbLoader      DB 加载器
     * @param l2TtlSeconds  L2 Redis 缓存 TTL（秒）
     * @param <T>           返回值类型
     * @return 缓存值或 DB 加载值
     */
    @SuppressWarnings("unchecked")
    public <T> T get(String key, Class<T> type, Supplier<T> dbLoader, long l2TtlSeconds) {
        // 1. L1 Caffeine 读取
        T value = getFromL1(key, type);
        if (value != null) {
            log.debug("[多级缓存] L1 命中: key={}", key);
            return value;
        }

        // 2. L2 Redis 读取
        value = getFromL2(key, type);
        if (value != null) {
            log.debug("[多级缓存] L2 命中: key={}", key);
            putToL1(key, value);
            return value;
        }

        // 3. 布隆过滤器检查（防止缓存穿透）
        if (!mightContain(key)) {
            log.debug("[多级缓存] 布隆过滤器判定不存在，跳过 DB: key={}", key);
            return null;
        }

        // 4. 空值缓存检查
        if (isNullValueCached(key)) {
            log.debug("[多级缓存] 空值缓存命中，跳过 DB: key={}", key);
            return null;
        }

        // 5. 分布式锁 + DB 加载（防止缓存击穿）
        String lockKey = LOCK_PREFIX + key;
        String lockValue = UUID.randomUUID().toString();
        boolean locked = acquireLock(lockKey, lockValue, LOCK_EXPIRE_SECONDS);

        try {
            if (locked) {
                // 双重检查（获取锁后再次检查 L2，避免并发重复加载）
                value = getFromL2(key, type);
                if (value != null) {
                    putToL1(key, value);
                    return value;
                }

                // DB 加载（L3）
                value = dbLoader.get();
                if (value != null) {
                    put(key, value, l2TtlSeconds);
                    addToBloomFilter(key);
                    log.info("[多级缓存] DB 加载并回填缓存: key={}", key);
                } else {
                    cacheNullValue(key);
                    log.info("[多级缓存] DB 空值，缓存空值标记: key={}", key);
                }
                return value;
            } else {
                // 未获取锁，短暂等待后重试
                try {
                    Thread.sleep(LOCK_RETRY_MILLIS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    log.warn("[多级缓存] 等待锁中断: key={}", key);
                }
                return get(key, type, dbLoader, l2TtlSeconds);
            }
        } finally {
            if (locked) {
                releaseLock(lockKey, lockValue);
            }
        }
    }

    /**
     * 异步加载（适用于非关键路径的缓存预热）
     *
     * @param key           缓存 key
     * @param type          目标类型
     * @param dbLoader      DB 加载器
     * @param l2TtlSeconds  L2 Redis 缓存 TTL（秒）
     */
    public <T> void getAsync(String key, Class<T> type, Supplier<T> dbLoader, long l2TtlSeconds) {
        asyncExecutor.submit(() -> {
            try {
                get(key, type, dbLoader, l2TtlSeconds);
            } catch (Exception e) {
                log.warn("[多级缓存] 异步加载失败: key={}", key, e);
            }
        });
    }

    /**
     * 写入缓存（L1 + L2）
     *
     * @param key         缓存 key
     * @param value       缓存值
     * @param ttlSeconds  TTL（秒）
     * @param <T>         值类型
     */
    public <T> void put(String key, T value, long ttlSeconds) {
        putToL1(key, value);
        putToL2(key, value, ttlSeconds);
        addToBloomFilter(key);
        log.debug("[多级缓存] 缓存写入: key={}, ttl={}s", key, ttlSeconds);
    }

    /**
     * 删除缓存（L1 + L2 + 空值缓存）
     *
     * @param key 缓存 key
     */
    public void evict(String key) {
        caffeineCache.invalidate(key);
        redisTemplate.delete(key);
        redisTemplate.delete(NULL_PREFIX + key);
        log.info("[多级缓存] 缓存失效: key={}", key);
    }

    /**
     * 批量删除缓存
     *
     * @param keys 缓存 key 列表
     */
    public void evictBatch(java.util.Collection<String> keys) {
        for (String key : keys) {
            evict(key);
        }
        log.info("[多级缓存] 批量缓存失效: count={}", keys.size());
    }

    // ======================== 私有方法：L1 / L2 读写 ========================

    @SuppressWarnings("unchecked")
    private <T> T getFromL1(String key, Class<T> type) {
        Object value = caffeineCache.getIfPresent(key);
        if (value == null) {
            return null;
        }
        if (type.isInstance(value)) {
            return (T) value;
        }
        log.warn("[多级缓存] L1 类型不匹配: key={}, expected={}, actual={}",
                key, type.getName(), value.getClass().getName());
        return null;
    }

    @SuppressWarnings("unchecked")
    private <T> T getFromL2(String key, Class<T> type) {
        Object value = redisTemplate.opsForValue().get(key);
        if (value == null) {
            return null;
        }
        if (type.isInstance(value)) {
            return (T) value;
        }
        log.warn("[多级缓存] L2 类型不匹配: key={}, expected={}, actual={}",
                key, type.getName(), value.getClass().getName());
        return null;
    }

    private <T> void putToL1(String key, T value) {
        caffeineCache.put(key, value);
    }

    private <T> void putToL2(String key, T value, long ttlSeconds) {
        redisTemplate.opsForValue().set(key, value, ttlSeconds, TimeUnit.SECONDS);
    }

    // ======================== 私有方法：空值缓存 ========================

    private boolean isNullValueCached(String key) {
        Object value = redisTemplate.opsForValue().get(NULL_PREFIX + key);
        return NULL_VALUE.equals(value);
    }

    private void cacheNullValue(String key) {
        redisTemplate.opsForValue().set(NULL_PREFIX + key, NULL_VALUE, NULL_TTL_SECONDS, TimeUnit.SECONDS);
    }

    // ======================== 私有方法：布隆过滤器（简单 Redis bitmap 实现） ========================

    /**
     * 检查 key 可能存在于布隆过滤器中
     *
     * @param key 缓存 key
     * @return true 表示可能存在（可能误判），false 表示一定不存在
     */
    private boolean mightContain(String key) {
        try {
            int[] hashes = bloomHashes(key);
            for (int hash : hashes) {
                int bitIndex = Math.abs(hash) % BLOOM_FILTER_SIZE;
                Boolean bit = stringRedisTemplate.opsForValue().getBit(BLOOM_FILTER_KEY, bitIndex);
                if (Boolean.FALSE.equals(bit)) {
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            log.warn("[多级缓存] 布隆过滤器检查异常，默认放行: key={}", key, e);
            return true; // 异常时放行，避免误杀正常请求
        }
    }

    /**
     * 将 key 添加到布隆过滤器
     *
     * @param key 缓存 key
     */
    private void addToBloomFilter(String key) {
        try {
            int[] hashes = bloomHashes(key);
            for (int hash : hashes) {
                int bitIndex = Math.abs(hash) % BLOOM_FILTER_SIZE;
                stringRedisTemplate.opsForValue().setBit(BLOOM_FILTER_KEY, bitIndex, true);
            }
        } catch (Exception e) {
            log.warn("[多级缓存] 布隆过滤器写入异常: key={}", key, e);
        }
    }

    /**
     * 布隆过滤器哈希函数（2 个简单哈希函数组合）
     *
     * @param key 缓存 key
     * @return 哈希值数组
     */
    private int[] bloomHashes(String key) {
        int h1 = key.hashCode();
        int h2 = java.util.Arrays.hashCode(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return new int[]{h1, h1 + h2};
    }

    // ======================== 私有方法：分布式锁（基于 Redis SETNX） ========================

    /**
     * 尝试获取分布式锁
     *
     * @param lockKey        锁 key
     * @param lockValue      锁值（唯一标识，用于释放时校验）
     * @param expireSeconds  锁过期时间（秒）
     * @return true 表示获取成功
     */
    private boolean acquireLock(String lockKey, String lockValue, int expireSeconds) {
        try {
            Boolean result = stringRedisTemplate.opsForValue().setIfAbsent(lockKey, lockValue, expireSeconds, TimeUnit.SECONDS);
            return Boolean.TRUE.equals(result);
        } catch (Exception e) {
            log.warn("[多级缓存] 获取锁异常: lockKey={}", lockKey, e);
            return false;
        }
    }

    /**
     * 释放分布式锁（仅当锁值匹配时才释放，防止误释放他人锁）
     *
     * @param lockKey   锁 key
     * @param lockValue 锁值
     */
    private void releaseLock(String lockKey, String lockValue) {
        try {
            String currentValue = stringRedisTemplate.opsForValue().get(lockKey);
            if (lockValue.equals(currentValue)) {
                stringRedisTemplate.delete(lockKey);
            } else {
                log.warn("[多级缓存] 锁值不匹配，跳过释放: lockKey={}", lockKey);
            }
        } catch (Exception e) {
            log.warn("[多级缓存] 释放锁异常: lockKey={}", lockKey, e);
        }
    }
}
