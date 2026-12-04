package com.simon.agentcraft.openclaw.interop;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 外部 Agent 注册表
 *
 * <p>管理 CrewAI、AutoGen、Dify 等外部 Agent 平台的注册、发现与能力匹配。
 * 数据存储在 Redis Hash 结构中，同时维护本地缓存以提高读取性能。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentRegistryService {

    private final RedisTemplate<String, Object> redisTemplate;

    // Redis Key 前缀
    private static final String REDIS_KEY_PREFIX = "agentcraft:interop:agent:";
    private static final String REDIS_INDEX_PLATFORM = "agentcraft:interop:platform:";

    // 本地缓存：agentId -> AgentRegistration
    private final Map<String, AgentInteropProtocol.AgentRegistration> localCache = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        try {
            loadFromRedis();
        } catch (Exception e) {
            log.warn("[AgentRegistryService] 从 Redis 加载外部 Agent 失败: {}", e.getMessage());
        }
        log.info("[AgentRegistryService] 初始化完成，已加载 {} 个外部 Agent", localCache.size());
    }

    /**
     * 注册外部 Agent
     */
    public void register(AgentInteropProtocol.AgentRegistration reg) {
        if (reg == null || reg.getAgentId() == null || reg.getAgentId().isBlank()) {
            throw new IllegalArgumentException("AgentRegistration 或 agentId 不能为空");
        }
        if (reg.getPlatform() == null || reg.getPlatform().isBlank()) {
            throw new IllegalArgumentException("platform 不能为空");
        }
        if (reg.getEndpoint() == null || reg.getEndpoint().isBlank()) {
            throw new IllegalArgumentException("endpoint 不能为空");
        }
        com.simon.agentcraft.security.SafeUrlValidator.validate(reg.getEndpoint());

        reg.setRegisteredAt(System.currentTimeMillis());
        reg.setLastHeartbeat(System.currentTimeMillis());
        reg.setStatus("ACTIVE");

        // 写入 Redis
        String redisKey = redisKey(reg.getAgentId());
        redisTemplate.opsForHash().put(redisKey, "agentId", reg.getAgentId());
        redisTemplate.opsForHash().put(redisKey, "platform", reg.getPlatform());
        redisTemplate.opsForHash().put(redisKey, "endpoint", reg.getEndpoint());
        redisTemplate.opsForHash().put(redisKey, "authToken", reg.getAuthToken());
        redisTemplate.opsForHash().put(redisKey, "registeredAt", reg.getRegisteredAt());
        redisTemplate.opsForHash().put(redisKey, "lastHeartbeat", reg.getLastHeartbeat());
        redisTemplate.opsForHash().put(redisKey, "status", reg.getStatus());

        // 更新平台索引
        String platformIndex = redisIndexPlatform(reg.getPlatform());
        redisTemplate.opsForSet().add(platformIndex, reg.getAgentId());

        // 更新本地缓存
        localCache.put(reg.getAgentId(), reg);

        log.info("[AgentRegistryService] 注册外部 Agent: agentId={} platform={} endpoint={}",
                reg.getAgentId(), reg.getPlatform(), reg.getEndpoint());
    }

    /**
     * 注销外部 Agent
     */
    public void unregister(String agentId) {
        AgentInteropProtocol.AgentRegistration reg = localCache.get(agentId);
        if (reg != null) {
            String platformIndex = redisIndexPlatform(reg.getPlatform());
            redisTemplate.opsForSet().remove(platformIndex, agentId);
        }
        redisTemplate.delete(redisKey(agentId));
        localCache.remove(agentId);
        log.info("[AgentRegistryService] 注销外部 Agent: agentId={}", agentId);
    }

    /**
     * 按平台发现可用 Agent
     */
    public List<AgentInteropProtocol.AgentRegistration> discover(String platform) {
        String platformIndex = redisIndexPlatform(platform);
        Set<Object> agentIds = redisTemplate.opsForSet().members(platformIndex);
        if (agentIds == null || agentIds.isEmpty()) {
            return List.of();
        }
        return agentIds.stream()
                .map(id -> getRegistration(id.toString()))
                .filter(Objects::nonNull)
                .filter(reg -> "ACTIVE".equals(reg.getStatus()))
                .collect(Collectors.toList());
    }

    /**
     * 按任务类型匹配最适合的 Agent
     *
     * <p>匹配策略：优先选择支持所需能力且状态为 ACTIVE 的 Agent，
     * 按优先级和最近心跳排序。</p>
     */
    public Optional<AgentInteropProtocol.AgentRegistration> matchCapability(String taskType) {
        return localCache.values().stream()
                .filter(reg -> "ACTIVE".equals(reg.getStatus()))
                .filter(reg -> reg.getCapabilities() != null)
                .filter(reg -> reg.getCapabilities().stream()
                        .anyMatch(cap -> cap.getName() != null && cap.getName().equalsIgnoreCase(taskType)))
                .max(Comparator.comparingLong(AgentInteropProtocol.AgentRegistration::getLastHeartbeat));
    }

    /**
     * 获取指定 Agent 注册信息
     */
    public AgentInteropProtocol.AgentRegistration getRegistration(String agentId) {
        // 先读本地缓存
        AgentInteropProtocol.AgentRegistration cached = localCache.get(agentId);
        if (cached != null) {
            return cached;
        }
        // 回退到 Redis
        return loadFromRedis(agentId);
    }

    /**
     * 获取所有已注册的外部 Agent
     */
    public List<AgentInteropProtocol.AgentRegistration> listAll() {
        return new ArrayList<>(localCache.values());
    }

    /**
     * 更新心跳时间
     */
    public void heartbeat(String agentId) {
        AgentInteropProtocol.AgentRegistration reg = localCache.get(agentId);
        if (reg != null) {
            long now = System.currentTimeMillis();
            reg.setLastHeartbeat(now);
            redisTemplate.opsForHash().put(redisKey(agentId), "lastHeartbeat", now);
        }
    }

    /**
     * 定期心跳检查：将长时间未心跳的 Agent 标记为 OFFLINE
     */
    @Scheduled(fixedDelayString = "${openclaw.interop.heartbeat-check-interval-ms:300000}")
    public void checkHeartbeats() {
        long now = System.currentTimeMillis();
        long timeout = 300000L; // 5分钟未心跳则标记为 OFFLINE

        for (Map.Entry<String, AgentInteropProtocol.AgentRegistration> entry : localCache.entrySet()) {
            AgentInteropProtocol.AgentRegistration reg = entry.getValue();
            if ("ACTIVE".equals(reg.getStatus()) && (now - reg.getLastHeartbeat() > timeout)) {
                reg.setStatus("OFFLINE");
                redisTemplate.opsForHash().put(redisKey(reg.getAgentId()), "status", "OFFLINE");
                log.warn("[AgentRegistryService] Agent 心跳超时标记为 OFFLINE: agentId={}", reg.getAgentId());
            }
        }
    }

    // ==================== 私有方法 ====================

    private String redisKey(String agentId) {
        return REDIS_KEY_PREFIX + agentId;
    }

    private String redisIndexPlatform(String platform) {
        return REDIS_INDEX_PLATFORM + platform;
    }

    private void loadFromRedis() {
        Set<String> keys = redisTemplate.keys(REDIS_KEY_PREFIX + "*");
        if (keys == null || keys.isEmpty()) {
            return;
        }
        for (String key : keys) {
            String agentId = key.substring(REDIS_KEY_PREFIX.length());
            loadFromRedis(agentId);
        }
    }

    private AgentInteropProtocol.AgentRegistration loadFromRedis(String agentId) {
        String key = redisKey(agentId);
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);
        if (entries == null || entries.isEmpty()) {
            return null;
        }
        AgentInteropProtocol.AgentRegistration reg = new AgentInteropProtocol.AgentRegistration();
        reg.setAgentId(safeString(entries.get("agentId")));
        reg.setPlatform(safeString(entries.get("platform")));
        reg.setEndpoint(safeString(entries.get("endpoint")));
        reg.setAuthToken(safeString(entries.get("authToken")));
        reg.setRegisteredAt(safeLong(entries.get("registeredAt")));
        reg.setLastHeartbeat(safeLong(entries.get("lastHeartbeat")));
        reg.setStatus(safeString(entries.get("status"), "ACTIVE"));
        localCache.put(agentId, reg);
        return reg;
    }

    private String safeString(Object obj) {
        return safeString(obj, null);
    }

    private String safeString(Object obj, String defaultVal) {
        return obj != null ? obj.toString() : defaultVal;
    }

    private long safeLong(Object obj) {
        if (obj == null) return 0L;
        if (obj instanceof Number num) return num.longValue();
        try {
            return Long.parseLong(obj.toString());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
