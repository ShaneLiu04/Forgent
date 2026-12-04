package com.simon.agentcraft.negotiation.mq;

import com.simon.agentcraft.negotiation.NegotiationEngine;
import com.simon.agentcraft.negotiation.NegotiationMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import com.rabbitmq.client.Channel;

import java.io.IOException;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 协商消息消费者
 * <p>
 * 监听 {@code negotiation.queue} 队列，接收协商消息后路由到 {@link NegotiationEngine} 处理。
 * 支持多线程并发处理，使用有界队列线程池（core=5, max=20, queue=100），避免消息洪峰拖垮系统。
 * 手动 ACK 模式，确保消息可靠消费。
 * </p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NegotiationMessageConsumer {

    private final NegotiationEngine negotiationEngine;

    /**
     * 协商消息处理线程池。
     * 使用有界队列，拒绝策略为 CallerRunsPolicy，避免高并发下任务无限堆积。
     */
    private final ExecutorService negotiationExecutor = new ThreadPoolExecutor(
            5, 20, 60L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(100),
            new ThreadPoolExecutor.CallerRunsPolicy());

    /**
     * 监听协商队列并消费消息
     *
     * @param messageBody 消息体（JSON 字符串）
     * @param channel     RabbitMQ Channel
     * @param deliveryTag 消息投递标签
     */
    @RabbitListener(queues = "${rabbitmq.queue.negotiation:negotiation.queue}",
            containerFactory = "rabbitListenerContainerFactory")
    public void onMessage(String messageBody, Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) {
        log.debug("[NegotiationMessageConsumer] 收到协商消息: deliveryTag={}, length={}", deliveryTag, messageBody.length());

        negotiationExecutor.submit(() -> {
            try {
                NegotiationMessage message = parseMessage(messageBody);
                if (message != null) {
                    negotiationEngine.sendMessage(message);
                    log.info("[NegotiationMessageConsumer] 协商消息已路由到引擎: negotiationId={}, type={}",
                            message.getNegotiationId(), message.getType());
                }
                // 手动确认消息
                channel.basicAck(deliveryTag, false);
            } catch (Exception e) {
                log.error("[NegotiationMessageConsumer] 协商消息处理失败: deliveryTag={}, error={}", deliveryTag, e.getMessage(), e);
                try {
                    // 处理失败，拒绝消息并重新入队（若持续失败会进入死信队列）
                    channel.basicNack(deliveryTag, false, true);
                } catch (IOException ioEx) {
                    log.error("[NegotiationMessageConsumer] 消息 Nack 失败: deliveryTag={}", deliveryTag, ioEx);
                }
            }
        });
    }

    /**
     * 解析 JSON 消息体为 NegotiationMessage
     *
     * @param messageBody JSON 字符串
     * @return 协商消息对象（解析失败返回 null）
     */
    private NegotiationMessage parseMessage(String messageBody) {
        try {
            com.alibaba.fastjson2.JSONObject json = com.alibaba.fastjson2.JSON.parseObject(messageBody);
            NegotiationMessage message = new NegotiationMessage();
            message.setMessageId(json.getString("messageId"));
            message.setSenderId(json.getString("senderId"));
            message.setReceiverId(json.getString("receiverId"));
            message.setNegotiationId(json.getString("negotiationId"));
            String typeStr = json.getString("type");
            if (typeStr != null) {
                message.setType(NegotiationMessage.MessageType.valueOf(typeStr));
            }
            message.setContent(json.getString("content"));
            long ts = json.getLongValue("timestamp");
            message.setTimestamp(ts > 0 ? Instant.ofEpochMilli(ts) : Instant.now());
            message.setPriority(json.getIntValue("priority"));
            return message;
        } catch (Exception e) {
            log.warn("[NegotiationMessageConsumer] 消息解析失败: body={}", messageBody, e);
            return null;
        }
    }
}
