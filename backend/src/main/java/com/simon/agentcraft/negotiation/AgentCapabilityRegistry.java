package com.simon.agentcraft.negotiation;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Agent 能力注册表
 * <p>
 * 存储每个 Agent 的能力评分、当前负载和可用状态，为协商引擎提供 Agent 选择依据。
 * 支持按能力维度查询最强 Agent、获取可用 Agent 列表，以及动态更新 Agent 状态。
 * </p>
 */
@Slf4j
@Component
public class AgentCapabilityRegistry {

    /** Agent 能力记录：agentId → 能力记录 */
    private final Map<String, AgentRecord> registry = new ConcurrentHashMap<>();

    /**
     * 注册 Agent 能力
     *
     * @param agentId      Agent 唯一标识
     * @param capabilities 能力评分 Map（能力名称 → 评分 0.0~1.0）
     */
    public void register(String agentId, Map<String, Double> capabilities) {
        AgentRecord record = registry.computeIfAbsent(agentId,
                k -> new AgentRecord(agentId, new ConcurrentHashMap<>(), 0, true));
        record.getCapabilities().putAll(capabilities);
        log.info("[AgentCapabilityRegistry] 注册 Agent 能力: agentId={}, capabilities={}", agentId, capabilities);
    }

    /**
     * 注销 Agent
     *
     * @param agentId Agent 唯一标识
     */
    public void unregister(String agentId) {
        registry.remove(agentId);
        log.info("[AgentCapabilityRegistry] 注销 Agent: agentId={}", agentId);
    }

    /**
     * 更新 Agent 可用状态
     *
     * @param agentId     Agent 唯一标识
     * @param available 是否可用
     */
    public void setAvailability(String agentId, boolean available) {
        AgentRecord record = registry.get(agentId);
        if (record != null) {
            record.setAvailability(available);
            log.debug("[AgentCapabilityRegistry] 更新 Agent 可用状态: agentId={}, available={}", agentId, available);
        }
    }

    /**
     * 更新 Agent 当前负载
     *
     * @param agentId Agent 唯一标识
     * @param load    当前负载（并发任务数）
     */
    public void setCurrentLoad(String agentId, int load) {
        AgentRecord record = registry.get(agentId);
        if (record != null) {
            record.setCurrentLoad(load);
            log.debug("[AgentCapabilityRegistry] 更新 Agent 负载: agentId={}, load={}", agentId, load);
        }
    }

    /**
     * 获取某能力最强的 Agent
     *
     * @param capability 能力名称
     * @return 能力最强的可用 Agent ID（无可用时返回 null）
     */
    public String getBestAgent(String capability) {
        return registry.values().stream()
                .filter(AgentRecord::isAvailable)
                .filter(r -> r.getCapabilities().containsKey(capability))
                .max(Comparator.comparingDouble(r -> r.getCapabilities().get(capability)))
                .map(AgentRecord::getAgentId)
                .orElse(null);
    }

    /**
     * 按能力排序获取可用 Agent 列表
     *
     * @param capability 能力名称
     * @return 按能力评分降序排列的 Agent ID 列表
     */
    public List<String> getAgentsByCapability(String capability) {
        return registry.values().stream()
                .filter(AgentRecord::isAvailable)
                .filter(r -> r.getCapabilities().containsKey(capability))
                .sorted(Comparator.comparingDouble((AgentRecord r) -> r.getCapabilities().get(capability)).reversed())
                .map(AgentRecord::getAgentId)
                .collect(Collectors.toList());
    }

    /**
     * 获取当前可用 Agent 列表
     *
     * @return 可用 Agent ID 列表
     */
    public List<String> getAvailableAgents() {
        return registry.values().stream()
                .filter(AgentRecord::isAvailable)
                .map(AgentRecord::getAgentId)
                .collect(Collectors.toList());
    }

    /**
     * 获取所有已注册 Agent
     *
     * @return Agent ID 列表
     */
    public List<String> getAllAgents() {
        return new ArrayList<>(registry.keySet());
    }

    /**
     * 获取 Agent 的某项能力评分
     *
     * @param agentId    Agent 唯一标识
     * @param capability 能力名称
     * @return 能力评分（不存在时返回 0.0）
     */
    public double getCapabilityScore(String agentId, String capability) {
        AgentRecord record = registry.get(agentId);
        if (record == null || record.getCapabilities() == null) {
            return 0.0;
        }
        return record.getCapabilities().getOrDefault(capability, 0.0);
    }

    /**
     * 获取 Agent 全部能力评分
     *
     * @param agentId Agent 唯一标识
     * @return 能力评分 Map
     */
    public Map<String, Double> getCapabilities(String agentId) {
        AgentRecord record = registry.get(agentId);
        if (record == null || record.getCapabilities() == null) {
            return Map.of();
        }
        return new HashMap<>(record.getCapabilities());
    }

    /**
     * Agent 能力记录
     */
    private static class AgentRecord {
        private final String agentId;
        private final Map<String, Double> capabilities;
        private volatile int currentLoad;
        private volatile boolean availability;

        AgentRecord(String agentId, Map<String, Double> capabilities, int currentLoad, boolean availability) {
            this.agentId = agentId;
            this.capabilities = capabilities;
            this.currentLoad = currentLoad;
            this.availability = availability;
        }

        String getAgentId() { return agentId; }
        Map<String, Double> getCapabilities() { return capabilities; }
        int getCurrentLoad() { return currentLoad; }
        void setCurrentLoad(int load) { this.currentLoad = load; }
        boolean isAvailable() { return availability; }
        void setAvailability(boolean available) { this.availability = available; }
    }
}
