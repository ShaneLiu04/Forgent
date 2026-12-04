package com.simon.agentcraft.mq.consumer;

import com.alibaba.fastjson2.JSONObject;
import com.rabbitmq.client.Channel;
import com.simon.agentcraft.mq.MessageConsumer;
import com.simon.agentcraft.mq.MessageProducer;
import com.simon.agentcraft.mq.RabbitMqConfig;
import com.simon.agentcraft.service.rag.RagPipeline;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;

/**
 * RAG 异步消费者
 * <p>
 * 监听 rag.pipeline.queue，调用 RagPipeline 进行异步 RAG 处理。
 * 处理完成后通过 MessageProducer 发送系统通知告知用户。
 * </p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RagPipelineConsumer extends MessageConsumer {

    private final RagPipeline ragPipeline;
    private final MessageProducer messageProducer;

    @Override
    protected String getQueueName() {
        return RabbitMqConfig.QUEUE_RAG_PIPELINE;
    }

    /**
     * 监听 RAG 异步处理队列（手动 ACK）
     */
    @RabbitListener(queues = RabbitMqConfig.QUEUE_RAG_PIPELINE, containerFactory = "rabbitListenerContainerFactory")
    public void onMessage(Message message, Channel channel) throws IOException {
        handleMessageWithRetry(message, channel);
    }

    @Override
    protected void processMessage(JSONObject messageBody) {
        Long conversationId = messageBody.getLong("conversationId");
        String query = messageBody.getString("query");
        List<Long> kbIds = messageBody.getList("kbIds", Long.class);
        Long userId = messageBody.getLong("userId");
        String userProfile = messageBody.getString("userProfile");

        if (query == null || userId == null) {
            log.error("[RagPipelineConsumer] 消息参数缺失: query={}, userId={}", query, userId);
            throw new IllegalArgumentException("query 和 userId 不能为空");
        }

        log.info("[RagPipelineConsumer] 开始异步 RAG 处理: conversationId={}, userId={}, query={}",
                conversationId, userId, query.substring(0, Math.min(query.length(), 50)));

        try {
            // 调用 RagPipeline 异步执行（无 SSE）
            Long resultConversationId = ragPipeline.executeAsync(
                    userId, conversationId, query, kbIds, userProfile);

            log.info("[RagPipelineConsumer] RAG 异步处理完成: conversationId={}", resultConversationId);

            // 发送系统通知告知用户
            messageProducer.sendNotification(
                    userId.toString(),
                    "RAG 异步任务完成",
                    "您的查询「" + query.substring(0, Math.min(query.length(), 30)) + "...」已处理完成，会话 ID：" + resultConversationId,
                    "success"
            );

        } catch (Exception e) {
            log.error("[RagPipelineConsumer] RAG 异步处理失败: conversationId={}, err={}", conversationId, e.getMessage(), e);

            // 发送失败通知
            messageProducer.sendNotification(
                    userId.toString(),
                    "RAG 异步任务失败",
                    "您的查询「" + query.substring(0, Math.min(query.length(), 30)) + "...」处理失败，请重试。错误：" + e.getMessage(),
                    "error"
            );

            throw new RuntimeException("RAG 异步处理失败: " + e.getMessage(), e);
        }
    }
}
