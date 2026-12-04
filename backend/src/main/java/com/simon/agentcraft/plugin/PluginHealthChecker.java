package com.simon.agentcraft.plugin;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 插件健康检查器
 * <p>每 60 秒检查一次插件状态，自动重启失败的插件。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "agentcraft.plugin", name = "enabled", havingValue = "true")
public class PluginHealthChecker {

    private final PluginRegistry pluginRegistry;
    private final PluginManager pluginManager;

    /**
     * 定时健康检查
     */
    @Scheduled(fixedRateString = "${agentcraft.plugin.health-check-interval-seconds:60}000")
    public void checkHealth() {
        List<PluginMetadata> plugins = pluginRegistry.listAll();
        if (plugins.isEmpty()) {
            return;
        }

        log.debug("[PluginHealthChecker] 开始插件健康检查, 数量: {}", plugins.size());
        for (PluginMetadata meta : plugins) {
            if (meta.getStatus() == PluginStatus.ERROR) {
                log.warn("[PluginHealthChecker] 检测到异常插件: name={}, errorCount={}",
                        meta.getName(), meta.getErrorCount());
                try {
                    if (meta.getJarPath() != null) {
                        pluginManager.restartPlugin(meta.getName());
                    } else {
                        // SPI 插件无法热重启，仅尝试重新初始化
                        PluginInterface instance = pluginRegistry.getInstance(meta.getName());
                        if (instance != null) {
                            instance.initialize();
                            pluginRegistry.updateStatus(meta.getName(), PluginStatus.LOADED);
                            log.info("[PluginHealthChecker] SPI 插件重新初始化成功: name={}", meta.getName());
                        }
                    }
                } catch (Exception e) {
                    log.error("[PluginHealthChecker] 插件自动恢复失败: name={}, error={}", meta.getName(), e.getMessage());
                }
            }
        }
    }
}
