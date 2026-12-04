package com.simon.agentcraft.plugin;

/**
 * 插件类型枚举
 */
public enum PluginType {
    /** RAG 扩展：增强检索链路 */
    RAG_EXTENSION,
    /** 工具：对外暴露可调用工具 */
    TOOL,
    /** UI 组件：前端渲染组件 */
    UI_COMPONENT,
    /** 通知：告警/消息通知通道 */
    NOTIFICATION
}
