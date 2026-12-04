package com.simon.agentcraft.plugin;

/**
 * 插件状态枚举
 */
public enum PluginStatus {
    /** 已加载 */
    LOADED,
    /** 运行中 */
    RUNNING,
    /** 已卸载 */
    UNLOADED,
    /** 错误 */
    ERROR,
    /** 重启中 */
    RESTARTING
}
