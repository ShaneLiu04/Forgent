package com.simon.agentcraft.mq;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 消息生产者
 * <p>
 * 统一封装所有消息发送方法，提供消息确认回调和失败回退逻辑。
 * 当 RabbitMQ 发送失败时，回退到 Redis 延迟队列。
 * </p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MessageProducer {

    private final RabbitTemplate rabbitTemplate;
    private final RedisTemplate<String, Object> redisTemplate;

    /** Redis 延迟队列 Key 前缀 */
    private static final String REDIS_DELAY_QUEUE_PREFIX = "mq:delay:";

    /**
     * 发送文档解析任务
     *
     * @param documentId  知识库文档 ID（knowledgeBaseId）
     * @param fileUrl     文件 URL
     * @param userId      用户 ID
     * @param versionId   版本 ID
     */
    public void sendDocumentParseTask(Long documentId, String fileUrl, Long userId, Long versionId) {
        JSONObject message = new JSONObject();
        message.put("documentId", documentId);
        message.put("fileUrl", fileUrl);
        message.put("userId", userId);
        message.put("versionId", versionId);
        message.put("timestamp", System.currentTimeMillis());
        message.put("messageType", "document.parse");

        sendWithFallback(RabbitMqConfig.EXCHANGE_AGENTCRAFT, RabbitMqConfig.QUEUE_DOCUMENT_PARSE, message);
        log.info("[MessageProducer] 发送文档解析任务: documentId={}, versionId={}, userId={}", documentId, versionId, userId);
    }

    /**
     * 发送 TechBlogHub 抓取任务
     *
     * @param sourceUrl     文章 URL
     * @param sourceType    来源类型（厂商名称）
     * @param taskId        任务 ID
     * @param articleId     文章记录 ID（可为 null）
     * @param autoTranslate 是否自动翻译
     */
    public void sendTechBlogCrawlTask(String sourceUrl, String sourceType, String taskId, Long articleId, boolean autoTranslate) {
        JSONObject message = new JSONObject();
        message.put("sourceUrl", sourceUrl);
        message.put("sourceType", sourceType);
        message.put("taskId", taskId);
        message.put("articleId", articleId);
        message.put("autoTranslate", autoTranslate);
        message.put("timestamp", System.currentTimeMillis());
        message.put("messageType", "techblog.crawl");

        sendWithFallback(RabbitMqConfig.EXCHANGE_AGENTCRAFT, RabbitMqConfig.QUEUE_TECHBLOG_CRAWL, message);
        log.info("[MessageProducer] 发送 TechBlogHub 抓取任务: sourceUrl={}, sourceType={}, taskId={}", sourceUrl, sourceType, taskId);
    }

    /**
     * 发送系统通知
     *
     * @param userId  用户 ID
     * @param title   通知标题
     * @param content 通知内容
     * @param type    通知类型（info/warning/error/success）
     */
    public void sendNotification(String userId, String title, String content, String type) {
        JSONObject message = new JSONObject();
        message.put("userId", userId);
        message.put("title", title);
        message.put("content", content);
        message.put("type", type);
        message.put("timestamp", System.currentTimeMillis());
        message.put("messageType", "notification");

        sendWithFallback(RabbitMqConfig.EXCHANGE_AGENTCRAFT, RabbitMqConfig.QUEUE_NOTIFICATION, message);
        log.info("[MessageProducer] 发送系统通知: userId={}, type={}, title={}", userId, type, title);
    }

    /**
     * 发送 RAG 异步处理任务
     *
     * @param conversationId 会话 ID
     * @param query          查询问题
     * @param kbIds          知识库范围
     * @param userId         用户 ID
     * @param userProfile    用户画像
     */
    public void sendRagPipelineTask(Long conversationId, String query, List<Long> kbIds,
                                     Long userId, String userProfile) {
        JSONObject message = new JSONObject();
        message.put("conversationId", conversationId);
        message.put("query", query);
        message.put("kbIds", kbIds);
        message.put("userId", userId);
        message.put("userProfile", userProfile);
        message.put("timestamp", System.currentTimeMillis());
        message.put("messageType", "rag.pipeline");

        sendWithFallback(RabbitMqConfig.EXCHANGE_AGENTCRAFT, RabbitMqConfig.QUEUE_RAG_PIPELINE, message);
        log.info("[MessageProducer] 发送 RAG 异步任务: conversationId={}, userId={}, query={}",
                conversationId, userId, query.substring(0, Math.min(query.length(), 50)));
    }

    /**
     * 通用发送方法，带失败回退到 Redis 延迟队列
     */
    public void sendWithFallback(String exchange, String routingKey, JSONObject message) {
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, JSON.toJSONString(message));
        } catch (Exception e) {
            log.error("[MessageProducer] RabbitMQ 发送失败，回退到 Redis 延迟队列: exchange={}, routingKey={}, err={}",
                    exchange, routingKey, e.getMessage());
            fallbackToRedis(routingKey, message);
        }
    }

    /**
     * 失败回退：将消息写入 Redis 延迟队列（ZSet，score 为当前时间 + 60 秒延迟）
     */
    private void fallbackToRedis(String routingKey, JSONObject message) {
        try {
            String redisKey = REDIS_DELAY_QUEUE_PREFIX + routingKey;
            // 延迟 60 秒后重试
            double score = System.currentTimeMillis() + 60_000;
            redisTemplate.opsForZSet().add(redisKey, JSON.toJSONString(message), score);
            log.info("[MessageProducer] 消息已回退到 Redis 延迟队列: key={}, score={}", redisKey, score);
        } catch (Exception redisEx) {
            log.error("[MessageProducer] Redis 延迟队列回退也失败: routingKey={}, err={}", routingKey, redisEx.getMessage());
        }
    }
}
