package com.simon.agentcraft.negotiation.mq;

import com.simon.agentcraft.mq.MessageProducer;
import com.simon.agentcraft.negotiation.NegotiationMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 协商消息生产者
 * <p>
 * 封装协商消息到 RabbitMQ 的发送逻辑，使用 Phase 2 已实现的 {@link MessageProducer} 发送消息。
 * 所有协商消息统一发送到 {@code negotiation.queue} 队列，确保消息持久化和可靠投递。
 * 发送失败时由 MessageProducer 内部回退到 Redis 延迟队列。
 * </p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NegotiationMessageProducer {

    private final MessageProducer messageProducer;

    /**
     * 发送协商消息到 RabbitMQ
     *
     * @param message 协商消息
     */
    public void sendNegotiationMessage(NegotiationMessage message) {
        if (message == null || message.getNegotiationId() == null) {
            log.warn("[NegotiationMessageProducer] 无效消息，忽略发送");
            return;
        }
        // 使用 MessageProducer 的通用发送能力，序列化消息为 JSON 并发送到指定队列
        com.alibaba.fastjson2.JSONObject jsonMessage = new com.alibaba.fastjson2.JSONObject();
        jsonMessage.put("messageId", message.getMessageId());
        jsonMessage.put("senderId", message.getSenderId());
        jsonMessage.put("receiverId", message.getReceiverId());
        jsonMessage.put("negotiationId", message.getNegotiationId());
        jsonMessage.put("type", message.getType() != null ? message.getType().name() : null);
        jsonMessage.put("content", message.getContent());
        jsonMessage.put("timestamp", message.getTimestamp() != null ? message.getTimestamp().toEpochMilli() : System.currentTimeMillis());
        jsonMessage.put("priority", message.getPriority());
        jsonMessage.put("messageType", "negotiation.message");

        messageProducer.sendWithFallback(
                com.simon.agentcraft.mq.RabbitMqConfig.EXCHANGE_AGENTCRAFT,
                com.simon.agentcraft.mq.RabbitMqConfig.QUEUE_NEGOTIATION,
                jsonMessage
        );
        log.info("[NegotiationMessageProducer] 发送协商消息: negotiationId={}, type={}, sender={}",
                message.getNegotiationId(), message.getType(), message.getSenderId());
    }
}
