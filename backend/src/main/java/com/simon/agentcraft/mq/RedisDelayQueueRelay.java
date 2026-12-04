package com.simon.agentcraft.mq;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * Redis 延迟队列补投
 *
 * <p>{@link MessageProducer} 在 RabbitMQ 不可用时把消息暂存到 {@code mq:delay:<routingKey>}（ZSet，score 为可重试时间）。
 * 本组件定时把到期消息重新投递到 RabbitMQ：先从 ZSet 删除（删除成功才算认领，多实例下不会重复投递），
 * 投递失败则以新的重试时间放回，直到 Broker 恢复。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisDelayQueueRelay {

    static final String PREFIX = "mq:delay:";
    static final List<String> ROUTING_KEYS = List.of(
            RabbitMqConfig.QUEUE_DOCUMENT_PARSE,
            RabbitMqConfig.QUEUE_TECHBLOG_CRAWL,
            RabbitMqConfig.QUEUE_NOTIFICATION,
            RabbitMqConfig.QUEUE_RAG_PIPELINE);
    private static final int BATCH = 50;
    private static final long RETRY_DELAY_MS = 60_000;

    private final RabbitTemplate rabbitTemplate;
    private final RedisTemplate<String, Object> redisTemplate;

    @Scheduled(fixedDelay = 30_000, initialDelay = 30_000)
    public void relay() {
        for (String routingKey : ROUTING_KEYS) {
            try {
                relayKey(routingKey, System.currentTimeMillis());
            } catch (Exception e) {
                log.debug("[DelayRelay] 读取延迟队列失败（Redis 不可用？）: key={}, err={}", routingKey, e.getMessage());
            }
        }
    }

    /** 处理单个 routingKey 的到期消息，返回成功补投的数量。 */
    int relayKey(String routingKey, long now) {
        String key = PREFIX + routingKey;
        Set<Object> due = redisTemplate.opsForZSet().rangeByScore(key, 0, now, 0, BATCH);
        if (due == null || due.isEmpty()) {
            return 0;
        }
        int sent = 0;
        for (Object payload : due) {
            Long claimed = redisTemplate.opsForZSet().remove(key, payload);
            if (claimed == null || claimed == 0) {
                continue;
            }
            try {
                rabbitTemplate.convertAndSend(RabbitMqConfig.EXCHANGE_AGENTCRAFT, routingKey, String.valueOf(payload));
                sent++;
            } catch (Exception e) {
                redisTemplate.opsForZSet().add(key, payload, now + RETRY_DELAY_MS);
                log.warn("[DelayRelay] RabbitMQ 仍不可用，稍后重试: key={}, err={}", key, e.getMessage());
                break;
            }
        }
        if (sent > 0) {
            log.info("[DelayRelay] 已补投 {} 条消息: routingKey={}", sent, routingKey);
        }
        return sent;
    }
}
