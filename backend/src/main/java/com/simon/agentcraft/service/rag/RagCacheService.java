package com.simon.agentcraft.service.rag;

import com.simon.agentcraft.config.AiConfigHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * RAG 高频问题缓存服务
 *
 * <p>策略：
 * <ol>
 *   <li>每次提问先对归一化问题计数（Redis Sorted Set，仅用于热度统计）</li>
 *   <li>频次 &ge; 阈值时把答案写入缓存；缓存键 = 归一化问题 + {@link RagCacheScope}（租户/用户/知识库）</li>
 *   <li>每条缓存同时登记到知识库反向索引，知识库内容变更时按知识库整体失效</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RagCacheService {

    private final RedisTemplate<String, Object> redisTemplate;
    private final AiConfigHolder aiConfigHolder;

    /** 问题频次 Sorted Set key */
    private static final String FREQ_KEY = "rag:freq";

    /** 缓存 key 前缀 */
    private static final String CACHE_PREFIX = "rag:cache:";

    /** 知识库反向索引前缀：rag:cache:kb:{kbId|all} → Set(cacheKey) */
    private static final String KB_INDEX_PREFIX = "rag:cache:kb:";

    // ======================== 公开 API ========================

    /**
     * 对问题文本做归一化处理（去首尾空格 + 折叠多余空白 + 小写）
     */
    public String normalize(String question) {
        if (question == null) return "";
        return question.trim().toLowerCase().replaceAll("\\s+", " ");
    }

    /**
     * 自增问题频次，返回自增后的频次值
     */
    public long incrementFrequency(String normalized) {
        try {
            Double score = redisTemplate.opsForZSet().incrementScore(FREQ_KEY, normalized, 1);
            return score == null ? 1L : score.longValue();
        } catch (Exception e) {
            log.warn("[RAG Cache] Redis 不可用，跳过频次统计: {}", e.getMessage());
            return 1L;
        }
    }

    /**
     * 查询问题当前频次（不自增）
     */
    public long getFrequency(String normalized) {
        try {
            Double score = redisTemplate.opsForZSet().score(FREQ_KEY, normalized);
            return score == null ? 0L : score.longValue();
        } catch (Exception e) {
            log.warn("[RAG Cache] Redis 不可用，频次按 0 处理: {}", e.getMessage());
            return 0L;
        }
    }

    /**
     * 从 Redis 获取缓存结果，未命中或 Redis 不可用时返回 null（问答照常走完整链路）
     */
    public RagCachedResult getCache(String normalized, RagCacheScope scope) {
        String key = cacheKey(normalized, scope);
        try {
            Object val = redisTemplate.opsForValue().get(key);
            if (val instanceof RagCachedResult result) {
                log.info("[RAG Cache] HIT  key={}", key);
                return result;
            }
        } catch (Exception e) {
            log.warn("[RAG Cache] Redis 不可用，跳过缓存读取: {}", e.getMessage());
        }
        return null;
    }

    /**
     * 将 RAG 结果写入缓存（仅当频次 &ge; 阈值且不是降级/拦截答案时才写入）
     */
    public void putCacheIfFrequent(String normalized, RagCacheScope scope, RagCachedResult result, long frequency) {
        if (result == null || result.isFallback()) {
            return;
        }
        int freqThreshold = aiConfigHolder.getInt("cache.freq_threshold", 3);
        long ttlHours = aiConfigHolder.getInt("cache.ttl_hours", 24);
        if (frequency < freqThreshold || ttlHours <= 0) {
            return;
        }
        String key = cacheKey(normalized, scope);
        try {
            redisTemplate.opsForValue().set(key, result, ttlHours, TimeUnit.HOURS);
            for (String tag : scope.indexTags()) {
                String indexKey = KB_INDEX_PREFIX + tag;
                redisTemplate.opsForSet().add(indexKey, key);
                redisTemplate.expire(indexKey, ttlHours, TimeUnit.HOURS);
            }
            log.info("[RAG Cache] WRITE key={} freq={} ttl={}h", key, frequency, ttlHours);
        } catch (Exception e) {
            log.warn("[RAG Cache] Redis 不可用，跳过缓存写入: {}", e.getMessage());
        }
    }

    /**
     * 知识库内容变更（上传/删除文档、删除知识库）后失效相关缓存。
     * 未限定知识库的缓存（检索范围是“全部可见知识库”）也一并失效。
     */
    public void evictByKnowledgeBase(Long kbId) {
        List<String> indexKeys = new ArrayList<>(2);
        if (kbId != null) {
            indexKeys.add(KB_INDEX_PREFIX + kbId);
        }
        indexKeys.add(KB_INDEX_PREFIX + RagCacheScope.ALL_KB);
        int evicted = 0;
        try {
            for (String indexKey : indexKeys) {
                Set<Object> members = redisTemplate.opsForSet().members(indexKey);
                if (members != null && !members.isEmpty()) {
                    List<String> keys = members.stream().map(String::valueOf).toList();
                    Long deleted = redisTemplate.delete(keys);
                    evicted += deleted == null ? 0 : deleted.intValue();
                }
                redisTemplate.delete(indexKey);
            }
            log.info("[RAG Cache] EVICT kbId={} evicted={}", kbId, evicted);
        } catch (Exception e) {
            log.warn("[RAG Cache] 按知识库失效缓存失败: kbId={}", kbId, e);
        }
    }

    /**
     * 查询频次 Top-N 的问题（供管理端监控使用）
     */
    public Set<ZSetOperations.TypedTuple<Object>> getTopFrequentQuestions(int topN) {
        return redisTemplate.opsForZSet().reverseRangeWithScores(FREQ_KEY, 0, topN - 1);
    }

    // ======================== 私有方法 ========================

    static String cacheKey(String normalized, RagCacheScope scope) {
        String material = scope.key() + "\n" + normalized;
        return CACHE_PREFIX + DigestUtils.md5DigestAsHex(material.getBytes(StandardCharsets.UTF_8));
    }
}
