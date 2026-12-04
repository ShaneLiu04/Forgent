package com.simon.agentcraft.memory;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SharedMemoryBus：共享记忆总线
 *
 * <p>替代原有的 ThreadLocal 模式（AgentToolContext），
 * 支持跨 Agent 的共享记忆读写。所有 Agent 通过共享记忆池交换信息。</p>
 *
 * <p>记忆层级：</p>
 * <ul>
 *   <li><b>Working Memory</b>：当前 Craft 的上下文、中间结果（Redis Hash，TTL=Craft生命周期）</li>
 *   <li><b>Semantic Memory</b>：结构化知识、事实（Redis Hash，用于跨 Craft 事实缓存）</li>
 *   <li><b>Episodic Memory</b>：历史 Craft 片段（Redis Hash，用于经验回放）</li>
 *   <li><b>Procedural Memory</b>：执行策略、提示词模板（Redis Hash）</li>
 * </ul>
 *
 * <p>当前实现使用 Redis Hash 作为语义/情景/程序记忆的轻量级持久化层，
 * 后续可平滑替换为 Milvus 向量检索或 MySQL 结构化表，而调用接口不变。</p>
 */
@Slf4j
@Component
public class SharedMemoryBus {

    private final RedisTemplate<String, Object> redisTemplate;

    // 内存缓存（用于高频读写，避免 Redis 往返）
    private final Map<String, Map<String, Object>> memoryCache = new ConcurrentHashMap<>();

    // 各记忆层在 Redis 中的 Key 前缀
    private static final String KEY_WORKING = "agentcraft:craft:%s";
    private static final String KEY_SEMANTIC = "agentcraft:craft:%s:semantic";
    private static final String KEY_EPISODIC = "agentcraft:craft:%s:episodic";
    private static final String KEY_PROCEDURAL = "agentcraft:craft:%s:procedural";

    // 全局程序记忆Key，独立于单个 Craft
    private static final String KEY_PROCEDURAL_GLOBAL = "agentcraft:procedural:global";

    // 用户级语义记忆Key前缀
    private static final String KEY_SEMANTIC_USER_PREFIX = "agentcraft:semantic:user:%s";

    // 默认 TTL：2 小时
    private static final Duration DEFAULT_TTL = Duration.ofHours(2);

    public SharedMemoryBus(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 初始化 Craft 的记忆空间
     */
    public void initCraft(String craftId) {
        String key = craftKey(craftId);
        redisTemplate.opsForHash().put(key, "status", "ACTIVE");
        redisTemplate.opsForHash().put(key, "createdAt", System.currentTimeMillis());
        redisTemplate.expire(key, DEFAULT_TTL);
        memoryCache.put(craftId, new ConcurrentHashMap<>());
        log.info("[SharedMemoryBus] 初始化 Craft 记忆空间: {}", craftId);
    }

    /**
     * 写入记忆（指定作用域）
     *
     * @param craftId  Craft ID
     * @param key      记忆键
     * @param value    记忆值
     * @param scope    作用域：WORKING / SEMANTIC / EPISODIC / PROCEDURAL
     */
    public void write(String craftId, String key, Object value, MemoryScope scope) {
        switch (scope) {
            case WORKING -> writeWorkingMemory(craftId, key, value);
            case SEMANTIC -> writeSemanticMemory(craftId, key, value);
            case EPISODIC -> writeEpisodicMemory(craftId, key, value);
            case PROCEDURAL -> writeProceduralMemory(craftId, key, value);
        }
    }

    /**
     * 快捷写入 Working Memory（默认作用域）
     */
    public void write(String craftId, String key, Object value) {
        writeWorkingMemory(craftId, key, value);
    }

    /**
     * 读取记忆（默认 Working Memory）
     */
    public Object read(String craftId, String key) {
        // 先读内存缓存
        Map<String, Object> cache = memoryCache.get(craftId);
        if (cache != null && cache.containsKey(key)) {
            return cache.get(key);
        }
        // 再读 Redis
        return redisTemplate.opsForHash().get(craftKey(craftId), key);
    }

    /**
     * 读取指定类型的记忆
     */
    public Object read(String craftId, String key, MemoryScope scope) {
        return switch (scope) {
            case WORKING -> readWorkingMemory(craftId, key);
            case SEMANTIC -> readSemanticMemory(craftId, key);
            case EPISODIC -> readEpisodicMemory(craftId, key);
            case PROCEDURAL -> readProceduralMemory(craftId, key);
        };
    }

    /**
     * 批量读取 Working Memory
     */
    public Map<String, Object> readAll(String craftId, List<String> keys) {
        Map<String, Object> result = new HashMap<>();
        for (String key : keys) {
            Object value = read(craftId, key);
            if (value != null) {
                result.put(key, value);
            }
        }
        return result;
    }

    /**
     * 读取指定作用域下的全部记忆
     */
    public Map<String, Object> readAll(String craftId, MemoryScope scope) {
        return readAll(craftId, scope, false);
    }

    /**
     * 读取指定作用域下的全部记忆，可选择是否包含全局程序记忆。
     *
     * @param craftId       Craft ID
     * @param scope         作用域
     * @param includeGlobal 仅对 PROCEDURAL 有效，是否合并全局程序记忆
     */
    public Map<String, Object> readAll(String craftId, MemoryScope scope, boolean includeGlobal) {
        String redisKey = scopeKey(craftId, scope);
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(redisKey);
        Map<String, Object> result = new HashMap<>();
        entries.forEach((k, v) -> result.put(k.toString(), v));

        if (scope == MemoryScope.PROCEDURAL && includeGlobal) {
            Map<Object, Object> globalEntries = redisTemplate.opsForHash().entries(KEY_PROCEDURAL_GLOBAL);
            globalEntries.forEach((k, v) -> result.putIfAbsent(k.toString(), v));
        }
        return result;
    }

    /**
     * 读取全局程序记忆。
     */
    public Map<String, Object> readGlobalProceduralMemory() {
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(KEY_PROCEDURAL_GLOBAL);
        Map<String, Object> result = new HashMap<>();
        entries.forEach((k, v) -> result.put(k.toString(), v));
        return result;
    }

    /**
     * 写入全局程序记忆。
     */
    public void writeGlobalProceduralMemory(String key, Object value) {
        redisTemplate.opsForHash().put(KEY_PROCEDURAL_GLOBAL, key, value);
    }

    /**
     * 读取用户级语义记忆（Redis 缓存层）。
     */
    public Map<String, Object> readUserSemanticMemory(Long userId) {
        String redisKey = String.format(KEY_SEMANTIC_USER_PREFIX, userId);
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(redisKey);
        Map<String, Object> result = new HashMap<>();
        entries.forEach((k, v) -> result.put(k.toString(), v));
        return result;
    }

    /**
     * 写入用户级语义记忆（Redis 缓存层）。
     */
    public void writeUserSemanticMemory(Long userId, String key, Object value) {
        String redisKey = String.format(KEY_SEMANTIC_USER_PREFIX, userId);
        redisTemplate.opsForHash().put(redisKey, key, value);
        redisTemplate.expire(redisKey, DEFAULT_TTL);
    }

    /**
     * 删除记忆
     */
    public void delete(String craftId, String key) {
        redisTemplate.opsForHash().delete(craftKey(craftId), key);
        Map<String, Object> cache = memoryCache.get(craftId);
        if (cache != null) {
            cache.remove(key);
        }
    }

    /**
     * 删除指定作用域的记忆
     */
    public void delete(String craftId, String key, MemoryScope scope) {
        redisTemplate.opsForHash().delete(scopeKey(craftId, scope), key);
    }

    /**
     * 清理 Craft 的全部记忆
     */
    public void clearCraft(String craftId) {
        redisTemplate.delete(craftKey(craftId));
        redisTemplate.delete(scopeKey(craftId, MemoryScope.SEMANTIC));
        redisTemplate.delete(scopeKey(craftId, MemoryScope.EPISODIC));
        redisTemplate.delete(scopeKey(craftId, MemoryScope.PROCEDURAL));
        memoryCache.remove(craftId);
        log.info("[SharedMemoryBus] 清理 Craft 记忆: {}", craftId);
    }

    /**
     * 获取 Craft 状态
     */
    public String getStatus(String craftId) {
        Object status = read(craftId, "status");
        return status != null ? status.toString() : "UNKNOWN";
    }

    /**
     * 记录 Agent 通信日志
     */
    public void logAgentCommunication(String craftId, String fromAgent, String toAgent, String message) {
        String key = "comm_" + fromAgent + "_" + toAgent + "_" + System.currentTimeMillis();
        write(craftId, key, Map.of(
                "from", fromAgent,
                "to", toAgent,
                "message", message,
                "timestamp", System.currentTimeMillis()
        ));
    }

    // ==================== Working Memory ====================

    private void writeWorkingMemory(String craftId, String key, Object value) {
        memoryCache.computeIfAbsent(craftId, k -> new ConcurrentHashMap<>()).put(key, value);
        redisTemplate.opsForHash().put(craftKey(craftId), key, value);
    }

    private Object readWorkingMemory(String craftId, String key) {
        return read(craftId, key);
    }

    // ==================== Semantic Memory ====================

    private void writeSemanticMemory(String craftId, String key, Object value) {
        String redisKey = scopeKey(craftId, MemoryScope.SEMANTIC);
        redisTemplate.opsForHash().put(redisKey, key, value);
        redisTemplate.expire(redisKey, DEFAULT_TTL);
        log.debug("[SharedMemoryBus] 写入 Semantic Memory: {}.{} = {}", craftId, key, value);
    }

    private Object readSemanticMemory(String craftId, String key) {
        return redisTemplate.opsForHash().get(scopeKey(craftId, MemoryScope.SEMANTIC), key);
    }

    // ==================== Episodic Memory ====================

    private void writeEpisodicMemory(String craftId, String key, Object value) {
        String redisKey = scopeKey(craftId, MemoryScope.EPISODIC);
        redisTemplate.opsForHash().put(redisKey, key, value);
        redisTemplate.expire(redisKey, DEFAULT_TTL);
        log.debug("[SharedMemoryBus] 写入 Episodic Memory: {}.{} = {}", craftId, key, value);
    }

    private Object readEpisodicMemory(String craftId, String key) {
        return redisTemplate.opsForHash().get(scopeKey(craftId, MemoryScope.EPISODIC), key);
    }

    // ==================== Procedural Memory ====================

    private void writeProceduralMemory(String craftId, String key, Object value) {
        String redisKey = scopeKey(craftId, MemoryScope.PROCEDURAL);
        redisTemplate.opsForHash().put(redisKey, key, value);
        redisTemplate.expire(redisKey, DEFAULT_TTL);
        log.debug("[SharedMemoryBus] 写入 Procedural Memory: {}.{} = {}", craftId, key, value);
    }

    private Object readProceduralMemory(String craftId, String key) {
        return redisTemplate.opsForHash().get(scopeKey(craftId, MemoryScope.PROCEDURAL), key);
    }

    // ==================== 工具方法 ====================

    private String craftKey(String craftId) {
        return String.format(KEY_WORKING, craftId);
    }

    private String scopeKey(String craftId, MemoryScope scope) {
        return switch (scope) {
            case WORKING -> craftKey(craftId);
            case SEMANTIC -> String.format(KEY_SEMANTIC, craftId);
            case EPISODIC -> String.format(KEY_EPISODIC, craftId);
            case PROCEDURAL -> String.format(KEY_PROCEDURAL, craftId);
        };
    }

    // ==================== 枚举 ====================

    public enum MemoryScope {
        WORKING,    // 工作记忆：当前 Craft 上下文
        SEMANTIC,   // 语义记忆：结构化知识
        EPISODIC,   // 情景记忆：历史经验
        PROCEDURAL  // 程序记忆：执行策略
    }
}
