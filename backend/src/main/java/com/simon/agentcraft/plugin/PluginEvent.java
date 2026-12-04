package com.simon.agentcraft.plugin;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEvent;

import java.util.Map;

/**
 * 插件事件
 * <p>支持插件间通信，通过 Spring Event 或外部 MQ 广播。</p>
 */
@Slf4j
public class PluginEvent extends ApplicationEvent {

    private final String pluginName;
    private final String eventType;
    private final Map<String, Object> payload;

    public PluginEvent(Object source, String pluginName, String eventType, Map<String, Object> payload) {
        super(source);
        this.pluginName = pluginName;
        this.eventType = eventType;
        this.payload = payload;
        log.info("[PluginEvent] 触发插件事件: pluginName={}, eventType={}", pluginName, eventType);
    }

    public String getPluginName() {
        return pluginName;
    }

    public String getEventType() {
        return eventType;
    }

    public Map<String, Object> getPayload() {
        return payload;
    }
}
