package com.simon.agentcraft.collab.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 实时协作配置属性
 */
@Data
@Component
@ConfigurationProperties(prefix = "agentcraft.collaboration")
public class CollabProperties {

    /**
     * 是否启用实时协作（默认关闭）
     */
    private boolean enabled = false;

    /**
     * 持久化间隔（秒），默认每 30 秒保存一次 Yjs 状态
     */
    private int persistIntervalSeconds = 30;

    /**
     * 单房间最大在线人数
     */
    private int maxUsersPerRoom = 20;

    /**
     * 用户 Awareness 超时时间（毫秒）
     */
    private int awarenessTimeoutMs = 30000;

    /**
     * 消息广播缓冲区大小
     */
    private int broadcastBufferSize = 256;

    /**
     * 离线编辑缓存时间（小时）
     */
    private int offlineCacheHours = 24;
}
