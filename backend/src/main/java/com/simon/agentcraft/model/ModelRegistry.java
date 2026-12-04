package com.simon.agentcraft.model;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 模型注册中心
 *
 * <p>统一管理所有可用模型实例，支持动态注册、注销与健康检查。</p>
 *
 * <p>特性：</p>
 * <ul>
 *   <li>基于 {@link ConcurrentHashMap} 的线程安全模型存储</li>
 *   <li>定时健康检查（默认 30 秒），自动标记不可用模型</li>
 *   <li>支持通过 Nacos 配置中心或 API 调用动态注册/注销</li>
 *   <li>启动时自动从 {@code agentcraft.models} 配置加载模型</li>
 * </ul>
 */
@Slf4j
@Component
public class ModelRegistry {

    private final Environment environment;
    private final RestTemplate restTemplate;

    /** 模型配置存储：key = modelName */
    private final ConcurrentHashMap<String, ModelConfig> models = new ConcurrentHashMap<>();

    /** 模型健康状态：key = modelName, value = true 表示健康 */
    private final ConcurrentHashMap<String, Boolean> healthStatus = new ConcurrentHashMap<>();

    /** 上次健康检查时间 */
    private final ConcurrentHashMap<String, Long> lastHealthCheckTime = new ConcurrentHashMap<>();

    /** 健康检查超时（毫秒） */
    private static final int HEALTH_CHECK_TIMEOUT_MS = 5000;

    /** 健康检查 URL 后缀 */
    private static final String DEFAULT_HEALTH_PATH = "/v1/models";

    public ModelRegistry(Environment environment, RestTemplate restTemplate) {
        this.environment = environment;
        this.restTemplate = restTemplate;
    }

    /**
     * 启动时从配置加载模型
     */
    @PostConstruct
    public void loadFromConfig() {
        try {
            Map<String, ModelConfig> configs = Binder.get(environment)
                    .bind("agentcraft.models", Bindable.mapOf(String.class, ModelConfig.class))
                    .orElse(new HashMap<>());

            for (Map.Entry<String, ModelConfig> entry : configs.entrySet()) {
                ModelConfig config = entry.getValue();
                if (config.getModelName() == null || config.getModelName().isBlank()) {
                    config.setModelName(entry.getKey());
                }
                register(config);
            }
            log.info("[ModelRegistry] 从配置加载 {} 个模型", configs.size());
        } catch (Exception e) {
            log.warn("[ModelRegistry] 从配置加载模型失败: {}", e.getMessage());
        }
    }

    // ==================== 注册与注销 ====================

    /**
     * 注册模型
     */
    public void register(ModelConfig config) {
        if (config == null || config.getModelName() == null || config.getModelName().isBlank()) {
            log.warn("[ModelRegistry] 注册失败：模型名称不能为空");
            return;
        }
        models.put(config.getModelName(), config);
        healthStatus.put(config.getModelName(), true); // 初始标记为健康，等待首次检查
        lastHealthCheckTime.put(config.getModelName(), System.currentTimeMillis());
        log.info("[ModelRegistry] 模型已注册: modelName={} tier={} baseUrl={}",
                config.getModelName(), config.getTier(), config.getBaseUrl());
    }

    /**
     * 注销模型
     */
    public void unregister(String modelName) {
        if (modelName == null || modelName.isBlank()) {
            return;
        }
        models.remove(modelName);
        healthStatus.remove(modelName);
        lastHealthCheckTime.remove(modelName);
        log.info("[ModelRegistry] 模型已注销: modelName={}", modelName);
    }

    /**
     * 根据模型名称获取配置
     */
    public ModelConfig getModel(String modelName) {
        return models.get(modelName);
    }

    /**
     * 获取所有可用模型（仅健康模型）
     */
    public List<ModelConfig> getAvailableModels() {
        return models.values().stream()
                .filter(m -> Boolean.TRUE.equals(healthStatus.get(m.getModelName())))
                .toList();
    }

    /**
     * 获取所有已注册模型（含不可用）
     */
    public List<ModelConfig> getAllModels() {
        return new ArrayList<>(models.values());
    }

    /**
     * 检查模型是否健康
     */
    public boolean isHealthy(String modelName) {
        return Boolean.TRUE.equals(healthStatus.get(modelName));
    }

    /**
     * 获取模型数量统计
     */
    public Map<String, Integer> getStats() {
        Map<String, Integer> stats = new HashMap<>();
        stats.put("total", models.size());
        stats.put("healthy", (int) healthStatus.values().stream().filter(Boolean::booleanValue).count());
        stats.put("unhealthy", (int) healthStatus.values().stream().filter(v -> !v).count());
        return stats;
    }

    // ==================== 健康检查 ====================

    /**
     * 定时健康检查（默认 30 秒一次）
     */
    @Scheduled(fixedRateString = "${agentcraft.model.health-check-interval-ms:30000}")
    public void healthCheck() {
        if (models.isEmpty()) {
            return;
        }
        log.debug("[ModelRegistry] 开始健康检查，共 {} 个模型", models.size());

        for (ModelConfig config : models.values()) {
            boolean healthy = pingModel(config);
            boolean previous = Boolean.TRUE.equals(healthStatus.get(config.getModelName()));
            healthStatus.put(config.getModelName(), healthy);
            lastHealthCheckTime.put(config.getModelName(), System.currentTimeMillis());

            if (healthy != previous) {
                if (healthy) {
                    log.info("[ModelRegistry] 模型恢复可用: modelName={}", config.getModelName());
                } else {
                    log.warn("[ModelRegistry] 模型不可用: modelName={} baseUrl={}",
                            config.getModelName(), config.getBaseUrl());
                }
            }
        }
    }

    /**
     * Ping 单个模型服务
     */
    private boolean pingModel(ModelConfig config) {
        if (config.getBaseUrl() == null || config.getBaseUrl().isBlank()) {
            return false;
        }
        try {
            String healthUrl = config.getBaseUrl() + DEFAULT_HEALTH_PATH;
            ResponseEntity<String> response = restTemplate.getForEntity(healthUrl, String.class);
            boolean ok = response.getStatusCode().is2xxSuccessful();
            log.debug("[ModelRegistry] 健康检查: modelName={} url={} status={}",
                    config.getModelName(), healthUrl, response.getStatusCode());
            return ok;
        } catch (ResourceAccessException e) {
            log.debug("[ModelRegistry] 模型连接超时: modelName={}", config.getModelName());
            return false;
        } catch (Exception e) {
            log.debug("[ModelRegistry] 健康检查异常: modelName={} error={}",
                    config.getModelName(), e.getMessage());
            return false;
        }
    }

    /**
     * 刷新模型注册表（从环境重新加载配置）
     */
    public void refresh() {
        log.info("[ModelRegistry] 刷新模型注册表");
        // 清理已注销的模型（保留当前注册表中的模型，重新加载配置补充）
        loadFromConfig();
        // 立即执行一次健康检查
        healthCheck();
    }
}
