package com.simon.agentcraft.mq;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.rabbitmq.client.Channel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * 消息消费者基础抽象类
 * <p>
 * 提供重试逻辑（手动实现，最大重试 3 次，间隔 5s / 10s / 30s 指数退避）
 * 和死信处理（手动 ACK，业务成功后才 ACK）。
 * </p>
 */
@Slf4j
public abstract class MessageConsumer {

    /** 最大重试次数 */
    private static final int MAX_RETRIES = 3;
    /** 指数退避间隔（毫秒） */
    private static final long[] BACKOFF_INTERVALS = {5000, 10000, 30000};

    /**
     * 处理消息的业务逻辑（由子类实现）
     */
    protected abstract void processMessage(JSONObject messageBody);

    /**
     * 获取监听队列名称（由子类实现）
     */
    protected abstract String getQueueName();

    /**
     * 带重试的消息处理入口
     * 使用手动 ACK 模式，业务成功后才 ACK；失败时进入重试或死信队列。
     */
    protected void handleMessageWithRetry(Message message, Channel channel) throws IOException {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();
        String bodyStr = new String(message.getBody());
        log.debug("[MessageConsumer] 收到消息: queue={}, deliveryTag={}", getQueueName(), deliveryTag);

        JSONObject messageBody;
        try {
            messageBody = JSON.parseObject(bodyStr);
        } catch (Exception e) {
            log.error("[MessageConsumer] 消息 JSON 解析失败，直接丢弃: body={}", bodyStr, e);
            channel.basicAck(deliveryTag, false);
            return;
        }

        int attempt = 0;
        Exception lastException = null;

        while (attempt < MAX_RETRIES) {
            try {
                processMessage(messageBody);
                // 业务成功，手动 ACK
                channel.basicAck(deliveryTag, false);
                log.info("[MessageConsumer] 消息处理成功并 ACK: queue={}, deliveryTag={}, attempt={}",
                        getQueueName(), deliveryTag, attempt + 1);
                return;
            } catch (Exception e) {
                lastException = e;
                attempt++;
                log.warn("[MessageConsumer] 消息处理失败: queue={}, deliveryTag={}, attempt={}/{}, err={}",
                        getQueueName(), deliveryTag, attempt, MAX_RETRIES, e.getMessage());
                if (attempt >= MAX_RETRIES) {
                    break;
                }
                // 指数退避等待
                long backoff = BACKOFF_INTERVALS[attempt - 1];
                try {
                    TimeUnit.MILLISECONDS.sleep(backoff);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    log.warn("[MessageConsumer] 重试等待被中断");
                    break;
                }
            }
        }

        // 超过最大重试次数，发送 NACK 并进入死信队列
        log.error("[MessageConsumer] 消息处理最终失败，进入死信队列: queue={}, deliveryTag={}, err={}",
                getQueueName(), deliveryTag, lastException != null ? lastException.getMessage() : "unknown");
        channel.basicNack(deliveryTag, false, false);
    }

    /**
     * 死信队列消费者（监听死信队列，记录日志并持久化失败消息）
     */
    @RabbitListener(queues = {
            RabbitMqConfig.DLX_DOCUMENT_PARSE,
            RabbitMqConfig.DLX_TECHBLOG_CRAWL,
            RabbitMqConfig.DLX_NOTIFICATION,
            RabbitMqConfig.DLX_RAG_PIPELINE
    }, containerFactory = "rabbitListenerContainerFactory")
    public void onDeadLetterMessage(Message message, Channel channel) throws IOException {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();
        String bodyStr = new String(message.getBody());
        String queue = message.getMessageProperties().getConsumerQueue();
        log.error("[MessageConsumer] 收到死信消息: queue={}, body={}", queue, bodyStr);
        // 死信消息直接 ACK（已记录日志，可扩展持久化到数据库或告警）
        channel.basicAck(deliveryTag, false);
    }
}
