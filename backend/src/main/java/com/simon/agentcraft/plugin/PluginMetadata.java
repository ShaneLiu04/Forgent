package com.simon.agentcraft.plugin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 插件注册表元数据
 * <p>记录插件运行时状态、加载信息及统计指标。</p>
 */
@Data
public class PluginMetadata {

    private String name;
    private String version;
    private PluginType type;
    private PluginStatus status;
    private String jarPath;
    private ClassLoader classLoader;
    private LocalDateTime loadTime;
    private LocalDateTime lastExecuteTime;
    private long executeCount;
    private long errorCount;
    private String errorMessage;
}
