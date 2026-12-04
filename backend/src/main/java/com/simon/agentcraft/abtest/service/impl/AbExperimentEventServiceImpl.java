package com.simon.agentcraft.abtest.service.impl;

import com.simon.agentcraft.abtest.entity.AbExperimentEvent;
import com.simon.agentcraft.abtest.mapper.AbExperimentEventMapper;
import com.simon.agentcraft.abtest.service.AbExperimentEventService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * A/B 实验事件写入服务实现
 *
 * <p>当前为同步单条写入，埋点调用位于 CraftEngine 主链路之外（doOnComplete / 反馈接口），
 * 对主链路延迟影响极小。后续若事件量增大，可改为 Spring Event 异步消费或批量写入。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AbExperimentEventServiceImpl implements AbExperimentEventService {

    private final AbExperimentEventMapper eventMapper;

    @Override
    public void recordEvent(AbExperimentEvent event) {
        try {
            eventMapper.insert(event);
        } catch (Exception e) {
            log.warn("[AbExperimentEventService] 事件写入失败: {}", e.getMessage());
        }
    }

    @Override
    public void recordImpression(Long experimentId, Long variantId, Long userId, String sessionId, long responseTimeMs) {
        AbExperimentEvent event = new AbExperimentEvent();
        event.setExperimentId(experimentId);
        event.setVariantId(variantId);
        event.setUserId(userId);
        event.setSessionId(sessionId);
        event.setEventType("impression");
        event.setValue((double) responseTimeMs);
        recordEvent(event);
    }

    @Override
    public void recordFallback(Long experimentId, Long variantId, Long userId, String sessionId) {
        AbExperimentEvent event = new AbExperimentEvent();
        event.setExperimentId(experimentId);
        event.setVariantId(variantId);
        event.setUserId(userId);
        event.setSessionId(sessionId);
        event.setEventType("fallback");
        event.setValue(1.0);
        recordEvent(event);
    }

    @Override
    public void recordFeedback(Long experimentId, Long variantId, Long userId, String sessionId, int rating) {
        AbExperimentEvent event = new AbExperimentEvent();
        event.setExperimentId(experimentId);
        event.setVariantId(variantId);
        event.setUserId(userId);
        event.setSessionId(sessionId);
        event.setEventType("feedback");
        event.setValue((double) rating);
        recordEvent(event);
    }
}
