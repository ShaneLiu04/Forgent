package com.simon.agentcraft.config.nacos;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.alibaba.nacos.api.config.ConfigService;
import com.alibaba.nacos.api.config.listener.Listener;
import com.alibaba.nacos.api.exception.NacosException;
import com.simon.agentcraft.config.AiConfigHolder;
import com.simon.agentcraft.config.WebSearchProperties;
import com.simon.agentcraft.masking.MaskingConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.Yaml;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * Nacos 配置监听器
 * 监听 agentcraft-config 配置变化，当配置变更时动态刷新系统各模块配置
 * 包含：AiConfigHolder、RagPipeline 参数、WebSearchProperties、MaskingConfig
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "nacos", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class NacosConfigListener implements ApplicationRunner {

    private final ConfigService configService;
    private final NacosConfig nacosConfig;
    private final AiConfigHolder aiConfigHolder;
    private final WebSearchProperties webSearchProperties;
    private final MaskingConfig maskingConfig;

    private volatile String previousConfig = "";

    @Override
    public void run(ApplicationArguments args) throws Exception {
        String dataId = nacosConfig.getDataId();
        String group = nacosConfig.getGroup();

        try {
            // 初始加载配置
            String initialConfig = configService.getConfig(dataId, group, 3000);
            if (initialConfig != null && !initialConfig.trim().isEmpty()) {
                previousConfig = initialConfig;
                log.info("[NacosConfigListener] 初始配置加载成功，长度={}", initialConfig.length());
            }

            // 注册 Nacos 配置监听器
            configService.addListener(dataId, group, new Listener() {
                @Override
                public Executor getExecutor() {
                    return null; // 使用 Nacos 默认线程池
                }

                @Override
                public void receiveConfigInfo(String config) {
                    handleConfigChange(config);
                }
            });
            log.info("[NacosConfigListener] Nacos 配置监听器已注册: dataId={}, group={}", dataId, group);
        } catch (NacosException e) {
            log.error("[NacosConfigListener] Nacos 监听器注册失败，回退到数据库配置: {}", e.getMessage());
        }
    }

    /**
     * 处理 Nacos 配置变更事件
     */
    private void handleConfigChange(String newConfig) {
        if (newConfig == null || newConfig.trim().isEmpty()) {
            log.warn("[NacosConfigListener] 收到空配置，忽略本次变更");
            return;
        }

        String oldConfig = previousConfig;
        previousConfig = newConfig;

        log.info("[NacosConfigListener] Nacos 配置发生变更，开始刷新系统配置...");
        long startTime = System.currentTimeMillis();

        try {
            // 解析 YAML 配置为嵌套 Map
            Map<String, Object> configMap = parseYamlConfig(newConfig);

            // 记录配置变更前后差异
            logConfigDiff(oldConfig, newConfig);

            // ① 刷新 AiConfigHolder（包含 LLM 参数、RAG 参数 chunk_size/top_k/temperature 等）
            aiConfigHolder.refreshAll(configMap);
            log.info("[NacosConfigListener] AiConfigHolder 刷新完成");

            // ② 刷新 WebSearchProperties
            refreshWebSearchProperties(configMap);
            log.info("[NacosConfigListener] WebSearchProperties 刷新完成");

            // ③ 刷新 MaskingConfig
            refreshMaskingConfig(configMap);
            log.info("[NacosConfigListener] MaskingConfig 刷新完成");

            long elapsed = System.currentTimeMillis() - startTime;
            log.info("[NacosConfigListener] 配置刷新完成，耗时 {}ms", elapsed);

        } catch (Exception e) {
            log.error("[NacosConfigListener] 配置刷新失败，回退到上一版本", e);
            previousConfig = oldConfig;
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseYamlConfig(String config) {
        Yaml yaml = new Yaml();
        return yaml.load(config);
    }

    /**
     * 记录配置变更前后差异（日志级别 INFO）
     */
    private void logConfigDiff(String oldConfig, String newConfig) {
        int oldLen = oldConfig != null ? oldConfig.length() : 0;
        int newLen = newConfig != null ? newConfig.length() : 0;
        log.info("[NacosConfigListener] 配置变更前后对比: 旧长度={}, 新长度={}, 差异={}",
                oldLen, newLen, newLen - oldLen);
    }

    /**
     * 刷新 WebSearchProperties 配置
     */
    @SuppressWarnings("unchecked")
    private void refreshWebSearchProperties(Map<String, Object> configMap) {
        try {
            Object webSearchObj = configMap.get("web_search");
            if (webSearchObj instanceof Map) {
                Map<String, Object> webSearchMap = (Map<String, Object>) webSearchObj;
                Object enabled = webSearchMap.get("enabled");
                if (enabled instanceof Boolean) {
                    boolean oldVal = webSearchProperties.isEnabled();
                    webSearchProperties.setEnabled((Boolean) enabled);
                    log.info("[NacosConfigListener] WebSearchProperties.enabled 变更: {} -> {}", oldVal, enabled);
                }
                Object endpoint = webSearchMap.get("tavily_endpoint");
                if (endpoint instanceof String) {
                    String oldVal = webSearchProperties.getTavilyEndpoint();
                    webSearchProperties.setTavilyEndpoint((String) endpoint);
                    log.info("[NacosConfigListener] WebSearchProperties.tavilyEndpoint 变更: {} -> {}", oldVal, endpoint);
                }
                Object apiKey = webSearchMap.get("api_key");
                if (apiKey instanceof String) {
                    webSearchProperties.setApiKey((String) apiKey);
                    log.info("[NacosConfigListener] WebSearchProperties.apiKey 已更新");
                }
                Object timeout = webSearchMap.get("timeout");
                if (timeout instanceof Number) {
                    webSearchProperties.setTimeout(Duration.ofSeconds(((Number) timeout).longValue()));
                    log.info("[NacosConfigListener] WebSearchProperties.timeout 已更新");
                }
            }
        } catch (Exception e) {
            log.warn("[NacosConfigListener] WebSearchProperties 刷新失败: {}", e.getMessage());
        }
    }

    /**
     * 刷新 MaskingConfig 配置
     */
    @SuppressWarnings("unchecked")
    private void refreshMaskingConfig(Map<String, Object> configMap) {
        try {
            Object agentcraftObj = configMap.get("agentcraft");
            if (agentcraftObj instanceof Map) {
                Map<String, Object> agentcraftMap = (Map<String, Object>) agentcraftObj;
                Object maskingObj = agentcraftMap.get("masking");
                if (maskingObj instanceof Map) {
                    Map<String, Object> maskingMap = (Map<String, Object>) maskingObj;
                    Object enabled = maskingMap.get("enabled");
                    if (enabled instanceof Boolean) {
                        boolean oldVal = maskingConfig.isEnabled();
                        maskingConfig.setEnabled((Boolean) enabled);
                        log.info("[NacosConfigListener] MaskingConfig.enabled 变更: {} -> {}", oldVal, enabled);
                    }
                    Object defaultLevel = maskingMap.get("default-level");
                    if (defaultLevel instanceof String) {
                        log.info("[NacosConfigListener] MaskingConfig.defaultLevel 变更: {} -> {}",
                                maskingConfig.getDefaultLevel(), defaultLevel);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("[NacosConfigListener] MaskingConfig 刷新失败: {}", e.getMessage());
        }
    }
}
