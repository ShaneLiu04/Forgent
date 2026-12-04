package com.simon.agentcraft.plugin;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

/**
 * 插件注册表
 * <p>使用 ConcurrentHashMap 存储插件元数据，保证线程安全。</p>
 */
@Slf4j
@Component
public class PluginRegistry {

    private final Map<String, PluginMetadata> plugins = new ConcurrentHashMap<>();
    private final Map<String, PluginInterface> instances = new ConcurrentHashMap<>();

    /**
     * 注册插件
     */
    public void register(PluginMetadata metadata, PluginInterface instance) {
        plugins.put(metadata.getName(), metadata);
        instances.put(metadata.getName(), instance);
        log.info("[PluginRegistry] 注册插件: name={}, version={}, type={}",
                metadata.getName(), metadata.getVersion(), metadata.getType());
    }

    /**
     * 注销插件
     */
    public void unregister(String name) {
        PluginMetadata meta = plugins.remove(name);
        PluginInterface instance = instances.remove(name);
        if (meta != null && instance != null) {
            try {
                instance.destroy();
                if (meta.getClassLoader() instanceof java.net.URLClassLoader cl) {
                    try {
                        cl.close();
                    } catch (Exception e) {
                        log.warn("[PluginRegistry] 关闭 ClassLoader 失败: {}", e.getMessage());
                    }
                }
            } catch (Exception e) {
                log.error("[PluginRegistry] 插件销毁异常: name={}, error={}", name, e.getMessage());
            }
        }
        log.info("[PluginRegistry] 注销插件: name={}", name);
    }

    /**
     * 获取插件实例
     */
    public PluginInterface getInstance(String name) {
        return instances.get(name);
    }

    /**
     * 获取插件元数据
     */
    public PluginMetadata getMetadata(String name) {
        return plugins.get(name);
    }

    /**
     * 列出所有插件
     */
    public List<PluginMetadata> listAll() {
        return Collections.unmodifiableList(new CopyOnWriteArrayList<>(plugins.values()));
    }

    /**
     * 列出指定类型的插件
     */
    public List<PluginMetadata> listByType(PluginType type) {
        return plugins.values().stream()
                .filter(p -> p.getType() == type)
                .collect(Collectors.toList());
    }

    /**
     * 是否存在
     */
    public boolean contains(String name) {
        return plugins.containsKey(name);
    }

    /**
     * 更新状态
     */
    public void updateStatus(String name, PluginStatus status) {
        PluginMetadata meta = plugins.get(name);
        if (meta != null) {
            meta.setStatus(status);
        }
    }

    /**
     * 记录执行
     */
    public void recordExecute(String name, boolean success) {
        PluginMetadata meta = plugins.get(name);
        if (meta != null) {
            meta.setExecuteCount(meta.getExecuteCount() + 1);
            meta.setLastExecuteTime(java.time.LocalDateTime.now());
            if (!success) {
                meta.setErrorCount(meta.getErrorCount() + 1);
            }
        }
    }
}
