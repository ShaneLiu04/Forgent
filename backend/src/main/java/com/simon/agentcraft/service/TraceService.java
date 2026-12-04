package com.simon.agentcraft.service;

import java.util.Map;

/**
 * 消息与 Craft 轨迹追踪服务
 */
public interface TraceService {

    /**
     * 获取单条消息的完整追踪信息
     */
    Map<String, Object> getMessageTrace(Long messageId, Long currentUserId);

    /**
     * 获取 Craft 执行轨迹
     */
    Map<String, Object> getCraftTrace(String craftId, Long currentUserId);
}
