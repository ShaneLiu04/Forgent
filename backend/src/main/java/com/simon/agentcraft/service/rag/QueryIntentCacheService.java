package com.simon.agentcraft.service.rag;

import com.alibaba.fastjson2.JSON;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.UUID;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Query Intent 缓存服务
 *
 * <p>基于 Embedding 的查询意图缓存：
 * <ul>
 *   <li>使用 Redis Hash 存储 query_embedding → 检索结果映射</li>
 *   <li>查询时通过余弦相似度（阈值 > 0.95）匹配缓存</li>
 *   <li>知识库版本更新时自动失效相关缓存（监听 knowledge base 更新事件）</li>
 * </ul>
 *
 * <p>存储结构：
 * <ul>
 *   <li>rag:intent_cache — Hash(queryKey → QueryIntentResult)</li>
 *   <li>rag:intent_cache:embeddings — Hash(queryKey → embedding JSON)</li>
 *   <li>rag:intent_cache:scope:{md5(scope)} — Set(该范围内的 queryKey)</li>
 *   <li>rag:intent_cache:kb:{kbId|all} — Set(queryKey)，知识库更新时整体失效</li>
 * </ul>
 *
 * @author AgentCraft-Claw
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QueryIntentCacheService {

    private final RedisTemplate<String, Object> redisTemplate;

    /** 缓存主 Hash key（queryKey → QueryIntentResult） */
    private static final String INTENT_CACHE_KEY = "rag:intent_cache";
    /** Embedding Hash key（queryKey → embedding JSON） */
    private static final String INTENT_EMBEDDING_KEY = "rag:intent_cache:embeddings";
    /** 范围索引前缀：rag:intent_cache:scope:{md5(scope)} → Set(queryKey)，相似度匹配只在同一范围内进行 */
    private static final String INTENT_SCOPE_INDEX_PREFIX = "rag:intent_cache:scope:";
    /** 知识库反向索引前缀：rag:intent_cache:kb:{kbId|all} → Set(queryKey) */
    private static final String INTENT_KB_INDEX_PREFIX = "rag:intent_cache:kb:";
    /** 余弦相似度阈值（> 0.95 视为命中） */
    private static final double SIMILARITY_THRESHOLD = 0.95;
    /** 缓存默认 TTL：24 小时 */
    private static final long CACHE_TTL_HOURS = 24;
    /** 单个范围内参与相似度匹配的最大条目数，避免线性扫描失控 */
    private static final int MAX_SCAN_PER_SCOPE = 500;

    // ======================== 公开 API ========================

    /**
     * 缓存查询结果
     *
     * @param query     原始查询文本
     * @param embedding 查询向量（Embedding 结果）
     * @param scope     缓存可见范围（租户/用户/知识库）
     * @param result    检索结果（包含 chunk_ids、answer、sources、provenance 等）
     */
    public void cacheQueryResult(String query, List<Float> embedding, RagCacheScope scope, QueryIntentResult result) {
        if (embedding == null || embedding.isEmpty() || result == null) {
            return;
        }
        String key = buildKey(scope, query);
        String embeddingJson = JSON.toJSONString(embedding);

        try {
            redisTemplate.opsForHash().put(INTENT_CACHE_KEY, key, result);
            redisTemplate.opsForHash().put(INTENT_EMBEDDING_KEY, key, embeddingJson);
            redisTemplate.expire(INTENT_CACHE_KEY, CACHE_TTL_HOURS, TimeUnit.HOURS);
            redisTemplate.expire(INTENT_EMBEDDING_KEY, CACHE_TTL_HOURS, TimeUnit.HOURS);

            String scopeIndex = scopeIndexKey(scope);
            redisTemplate.opsForSet().add(scopeIndex, key);
            redisTemplate.expire(scopeIndex, CACHE_TTL_HOURS, TimeUnit.HOURS);

            Set<String> tags = new LinkedHashSet<>(scope.indexTags());
            extractKbIds(result).forEach(id -> tags.add(String.valueOf(id)));
            for (String tag : tags) {
                String kbIndex = INTENT_KB_INDEX_PREFIX + tag;
                redisTemplate.opsForSet().add(kbIndex, key);
                redisTemplate.expire(kbIndex, CACHE_TTL_HOURS, TimeUnit.HOURS);
            }

            log.info("[QueryIntentCache] 缓存写入: key={}", key);
        } catch (Exception e) {
            log.warn("[QueryIntentCache] 缓存写入失败: key={}", key, e);
        }
    }

    /**
     * 在同一范围内按余弦相似度查找缓存结果。
     *
     * @param query     原始查询文本
     * @param embedding 查询向量
     * @param scope     缓存可见范围
     * @return 命中则返回 QueryIntentResult，未命中返回 null
     */
    public QueryIntentResult findCachedResult(String query, List<Float> embedding, RagCacheScope scope) {
        if (embedding == null || embedding.isEmpty()) {
            return null;
        }
        try {
            Set<Object> keys = redisTemplate.opsForSet().members(scopeIndexKey(scope));
            if (keys == null || keys.isEmpty()) {
                return null;
            }

            String bestKey = null;
            double bestSimilarity = SIMILARITY_THRESHOLD;
            int scanned = 0;
            for (Object keyObj : keys) {
                if (++scanned > MAX_SCAN_PER_SCOPE) {
                    break;
                }
                String key = String.valueOf(keyObj);
                Object cachedEmbeddingJson = redisTemplate.opsForHash().get(INTENT_EMBEDDING_KEY, key);
                if (cachedEmbeddingJson == null) {
                    redisTemplate.opsForSet().remove(scopeIndexKey(scope), key);
                    continue;
                }
                List<Float> cachedEmbedding = JSON.parseArray(cachedEmbeddingJson.toString(), Float.class);
                if (cachedEmbedding == null || cachedEmbedding.size() != embedding.size()) {
                    continue;
                }
                double similarity = cosineSimilarity(embedding, cachedEmbedding);
                if (similarity >= bestSimilarity) {
                    bestSimilarity = similarity;
                    bestKey = key;
                }
            }

            if (bestKey != null) {
                Object result = redisTemplate.opsForHash().get(INTENT_CACHE_KEY, bestKey);
                if (result instanceof QueryIntentResult intentResult) {
                    log.info("[QueryIntentCache] 命中缓存: similarity={}", String.format("%.4f", bestSimilarity));
                    return intentResult;
                }
            }
            return null;
        } catch (Exception e) {
            log.warn("[QueryIntentCache] 查找缓存异常", e);
            return null;
        }
    }

    /**
     * 按知识库 ID 失效相关缓存（含未限定知识库范围的缓存）。
     *
     * @param kbId 知识库 ID
     */
    public void evictByKnowledgeBase(Long kbId) {
        List<String> indexKeys = new ArrayList<>(2);
        if (kbId != null) {
            indexKeys.add(INTENT_KB_INDEX_PREFIX + kbId);
        }
        indexKeys.add(INTENT_KB_INDEX_PREFIX + RagCacheScope.ALL_KB);
        try {
            int evicted = 0;
            for (String indexKey : indexKeys) {
                Set<Object> members = redisTemplate.opsForSet().members(indexKey);
                if (members != null && !members.isEmpty()) {
                    Object[] keys = members.stream().map(String::valueOf).toArray();
                    redisTemplate.opsForHash().delete(INTENT_CACHE_KEY, keys);
                    redisTemplate.opsForHash().delete(INTENT_EMBEDDING_KEY, keys);
                    evicted += keys.length;
                }
                redisTemplate.delete(indexKey);
            }
            log.info("[QueryIntentCache] 按知识库失效缓存: kbId={}, evicted={}", kbId, evicted);
        } catch (Exception e) {
            log.warn("[QueryIntentCache] 按知识库失效缓存异常: kbId={}", kbId, e);
        }
    }

    // ======================== 私有方法 ========================

    static String buildKey(RagCacheScope scope, String query) {
        String material = scope.key() + "\n" + (query == null ? "" : query);
        return UUID.nameUUIDFromBytes(material.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static String scopeIndexKey(RagCacheScope scope) {
        return INTENT_SCOPE_INDEX_PREFIX + DigestUtils.md5DigestAsHex(scope.key().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 计算两个向量的余弦相似度
     *
     * @param a 向量 a
     * @param b 向量 b
     * @return 余弦相似度（范围 [-1, 1]）
     */
    private double cosineSimilarity(List<Float> a, List<Float> b) {
        if (a.size() != b.size()) {
            return 0.0;
        }
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.size(); i++) {
            float av = a.get(i);
            float bv = b.get(i);
            dot += av * bv;
            normA += av * av;
            normB += bv * bv;
        }
        double denom = Math.sqrt(normA) * Math.sqrt(normB);
        return denom < 1e-9 ? 0.0 : dot / denom;
    }

    /**
     * 从 QueryIntentResult 的 sources 中提取关联的知识库 ID
     */
    private Set<Long> extractKbIds(QueryIntentResult result) {
        if (result.getSources() == null) {
            return java.util.Collections.emptySet();
        }
        return result.getSources().stream()
                .map(s -> s.get("knowledgeBaseId"))
                .filter(Objects::nonNull)
                .map(o -> {
                    try {
                        return Long.parseLong(o.toString());
                    } catch (NumberFormatException e) {
                        return null;
                    }
                })
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }
}
