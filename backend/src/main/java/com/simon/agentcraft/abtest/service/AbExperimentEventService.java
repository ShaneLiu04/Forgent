package com.simon.agentcraft.abtest.service;

import com.simon.agentcraft.abtest.entity.AbExperimentEvent;

/**
 * A/B 实验事件写入服务接口
 *
 * <p>事件写入走独立接口，便于后续切换为异步批量写入或消息队列。</p>
 */
public interface AbExperimentEventService {

    /**
     * 写入单条事件
     */
    void recordEvent(AbExperimentEvent event);

    /**
     * 记录 impression 事件（含响应时间）
     */
    void recordImpression(Long experimentId, Long variantId, Long userId, String sessionId, long responseTimeMs);

    /**
     * 记录 fallback 事件
     */
    void recordFallback(Long experimentId, Long variantId, Long userId, String sessionId);

    /**
     * 记录 feedback 事件
     */
    void recordFeedback(Long experimentId, Long variantId, Long userId, String sessionId, int rating);
}
