package com.simon.agentcraft.mq;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.SimpleMessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 配置类
 * <p>
 * 配置内容：
 * <ul>
 *   <li>ConnectionFactory（连接池参数）</li>
 *   <li>Exchange：agentcraft.direct（direct 类型）</li>
 *   <li>Queue：文档解析、TechBlogHub 抓取、系统通知、RAG 异步处理</li>
 *   <li>绑定关系：每个 queue 绑定到 exchange，routingKey 与 queue 名一致</li>
 *   <li>死信队列：带 TTL 的消息过期处理</li>
 *   <li>手动 ACK 与 prefetch 配置</li>
 * </ul>
 */
@Slf4j
@Configuration
public class RabbitMqConfig {

    /** 直连交换机名称 */
    public static final String EXCHANGE_AGENTCRAFT = "agentcraft.direct";

    /** 文档解析队列 */
    public static final String QUEUE_DOCUMENT_PARSE = "document.parse.queue";
    /** TechBlogHub 抓取队列 */
    public static final String QUEUE_TECHBLOG_CRAWL = "techblog.crawl.queue";
    /** 系统通知队列 */
    public static final String QUEUE_NOTIFICATION = "notification.queue";
    /** RAG 异步处理队列 */
    public static final String QUEUE_RAG_PIPELINE = "rag.pipeline.queue";
    /** 协商消息队列 */
    public static final String QUEUE_NEGOTIATION = "negotiation.queue";

    /** 文档解析死信队列 */
    public static final String DLX_DOCUMENT_PARSE = "dlx.document.parse.queue";
    /** TechBlogHub 抓取死信队列 */
    public static final String DLX_TECHBLOG_CRAWL = "dlx.techblog.crawl.queue";
    /** 系统通知死信队列 */
    public static final String DLX_NOTIFICATION = "dlx.notification.queue";
    /** RAG 异步处理死信队列 */
    public static final String DLX_RAG_PIPELINE = "dlx.rag.pipeline.queue";
    /** 协商消息死信队列 */
    public static final String DLX_NEGOTIATION = "dlx.negotiation.queue";

    @Value("${spring.rabbitmq.host:localhost}")
    private String rabbitmqHost;

    @Value("${spring.rabbitmq.port:5672}")
    private int rabbitmqPort;

    @Value("${spring.rabbitmq.username:guest}")
    private String rabbitmqUsername;

    @Value("${spring.rabbitmq.password:guest}")
    private String rabbitmqPassword;

    @Value("${spring.rabbitmq.virtual-host:/}")
    private String rabbitmqVirtualHost;

    @Value("${rabbitmq.listener.max-concurrent-consumers:10}")
    private int maxConcurrentConsumers;

    @Value("${rabbitmq.listener.min-concurrent-consumers:5}")
    private int minConcurrentConsumers;

    @Value("${rabbitmq.listener.prefetch-count:50}")
    private int prefetchCount;

    /**
     * 配置 ConnectionFactory（连接池参数）
     */
    @Bean
    public ConnectionFactory connectionFactory() {
        CachingConnectionFactory factory = new CachingConnectionFactory();
        factory.setHost(rabbitmqHost);
        factory.setPort(rabbitmqPort);
        factory.setUsername(rabbitmqUsername);
        factory.setPassword(rabbitmqPassword);
        factory.setVirtualHost(rabbitmqVirtualHost);
        // 开启发布确认和发布返回（用于消息可靠性投递）
        factory.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
        factory.setPublisherReturns(true);
        // 连接池配置
        factory.setChannelCacheSize(25);
        factory.setConnectionTimeout(30000);
        log.info("[RabbitMqConfig] RabbitMQ 连接工厂配置完成: host={}, port={}, virtualHost={}",
                rabbitmqHost, rabbitmqPort, rabbitmqVirtualHost);
        return factory;
    }

    /**
     * 声明 Exchange：agentcraft.direct（direct 类型）
     */
    @Bean
    public DirectExchange agentcraftDirectExchange() {
        return ExchangeBuilder.directExchange(EXCHANGE_AGENTCRAFT).durable(true).build();
    }

    // ==================== 主队列 ====================

    @Bean
    public Queue documentParseQueue() {
        return QueueBuilder.durable(QUEUE_DOCUMENT_PARSE)
                .withArgument("x-dead-letter-exchange", EXCHANGE_AGENTCRAFT)
                .withArgument("x-dead-letter-routing-key", DLX_DOCUMENT_PARSE)
                .build();
    }

    @Bean
    public Queue techblogCrawlQueue() {
        return QueueBuilder.durable(QUEUE_TECHBLOG_CRAWL)
                .withArgument("x-dead-letter-exchange", EXCHANGE_AGENTCRAFT)
                .withArgument("x-dead-letter-routing-key", DLX_TECHBLOG_CRAWL)
                .build();
    }

    @Bean
    public Queue notificationQueue() {
        return QueueBuilder.durable(QUEUE_NOTIFICATION)
                .withArgument("x-dead-letter-exchange", EXCHANGE_AGENTCRAFT)
                .withArgument("x-dead-letter-routing-key", DLX_NOTIFICATION)
                .build();
    }

    @Bean
    public Queue ragPipelineQueue() {
        return QueueBuilder.durable(QUEUE_RAG_PIPELINE)
                .withArgument("x-dead-letter-exchange", EXCHANGE_AGENTCRAFT)
                .withArgument("x-dead-letter-routing-key", DLX_RAG_PIPELINE)
                .build();
    }

    @Bean
    public Queue negotiationQueue() {
        return QueueBuilder.durable(QUEUE_NEGOTIATION)
                .withArgument("x-dead-letter-exchange", EXCHANGE_AGENTCRAFT)
                .withArgument("x-dead-letter-routing-key", DLX_NEGOTIATION)
                .build();
    }

    // ==================== 死信队列 ====================

    @Bean
    public Queue dlxDocumentParseQueue() {
        return QueueBuilder.durable(DLX_DOCUMENT_PARSE)
                // TTL 30 分钟（30 * 60 * 1000 = 1800000 ms）
                .withArgument("x-message-ttl", 30 * 60 * 1000)
                .build();
    }

    @Bean
    public Queue dlxTechblogCrawlQueue() {
        return QueueBuilder.durable(DLX_TECHBLOG_CRAWL)
                // TTL 1 小时（60 * 60 * 1000 = 3600000 ms）
                .withArgument("x-message-ttl", 60 * 60 * 1000)
                .build();
    }

    @Bean
    public Queue dlxNotificationQueue() {
        return QueueBuilder.durable(DLX_NOTIFICATION).build();
    }

    @Bean
    public Queue dlxRagPipelineQueue() {
        return QueueBuilder.durable(DLX_RAG_PIPELINE).build();
    }

    @Bean
    public Queue dlxNegotiationQueue() {
        return QueueBuilder.durable(DLX_NEGOTIATION).build();
    }

    // ==================== 绑定关系 ====================

    @Bean
    public Binding documentParseBinding() {
        return BindingBuilder.bind(documentParseQueue()).to(agentcraftDirectExchange()).with(QUEUE_DOCUMENT_PARSE);
    }

    @Bean
    public Binding techblogCrawlBinding() {
        return BindingBuilder.bind(techblogCrawlQueue()).to(agentcraftDirectExchange()).with(QUEUE_TECHBLOG_CRAWL);
    }

    @Bean
    public Binding notificationBinding() {
        return BindingBuilder.bind(notificationQueue()).to(agentcraftDirectExchange()).with(QUEUE_NOTIFICATION);
    }

    @Bean
    public Binding ragPipelineBinding() {
        return BindingBuilder.bind(ragPipelineQueue()).to(agentcraftDirectExchange()).with(QUEUE_RAG_PIPELINE);
    }

    @Bean
    public Binding negotiationBinding() {
        return BindingBuilder.bind(negotiationQueue()).to(agentcraftDirectExchange()).with(QUEUE_NEGOTIATION);
    }

    // 死信队列绑定
    @Bean
    public Binding dlxDocumentParseBinding() {
        return BindingBuilder.bind(dlxDocumentParseQueue()).to(agentcraftDirectExchange()).with(DLX_DOCUMENT_PARSE);
    }

    @Bean
    public Binding dlxTechblogCrawlBinding() {
        return BindingBuilder.bind(dlxTechblogCrawlQueue()).to(agentcraftDirectExchange()).with(DLX_TECHBLOG_CRAWL);
    }

    @Bean
    public Binding dlxNotificationBinding() {
        return BindingBuilder.bind(dlxNotificationQueue()).to(agentcraftDirectExchange()).with(DLX_NOTIFICATION);
    }

    @Bean
    public Binding dlxRagPipelineBinding() {
        return BindingBuilder.bind(dlxRagPipelineQueue()).to(agentcraftDirectExchange()).with(DLX_RAG_PIPELINE);
    }

    @Bean
    public Binding dlxNegotiationBinding() {
        return BindingBuilder.bind(dlxNegotiationQueue()).to(agentcraftDirectExchange()).with(DLX_NEGOTIATION);
    }

    /**
     * 消息转换器（使用 SimpleMessageConverter，消息体以 JSON 字符串传输）
     */
    @Bean
    public SimpleMessageConverter simpleMessageConverter() {
        return new SimpleMessageConverter();
    }

    /**
     * RabbitTemplate 配置
     * 启用消息确认回调和失败回退逻辑
     */
    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(simpleMessageConverter());
        template.setMandatory(true);
        // 消息确认回调
        template.setConfirmCallback((correlationData, ack, cause) -> {
            if (!ack) {
                log.warn("[RabbitTemplate] 消息发送被 nack: correlationData={}, cause={}", correlationData, cause);
            } else {
                log.debug("[RabbitTemplate] 消息发送成功确认: correlationData={}", correlationData);
            }
        });
        // 不可路由消息回退回调
        template.setReturnsCallback(returned -> {
            log.warn("[RabbitTemplate] 消息不可路由: exchange={}, routingKey={}, replyCode={}, replyText={}",
                    returned.getExchange(), returned.getRoutingKey(), returned.getReplyCode(), returned.getReplyText());
        });
        return template;
    }

    /**
     * Listener Container Factory（手动 ACK 配置）
     */
    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(ConnectionFactory connectionFactory) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setConcurrentConsumers(minConcurrentConsumers);
        factory.setMaxConcurrentConsumers(maxConcurrentConsumers);
        factory.setPrefetchCount(prefetchCount);
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setMessageConverter(simpleMessageConverter());
        log.info("[RabbitMqConfig] Listener Container 配置完成: minConcurrent={}, maxConcurrent={}, prefetch={}",
                minConcurrentConsumers, maxConcurrentConsumers, prefetchCount);
        return factory;
    }

    /**
     * 批量 Listener Container Factory（用于 TechBlogHub 批量消费）
     */
    @Bean
    public SimpleRabbitListenerContainerFactory batchListenerContainerFactory(ConnectionFactory connectionFactory) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setConcurrentConsumers(3);
        factory.setMaxConcurrentConsumers(6);
        factory.setPrefetchCount(10);
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setMessageConverter(simpleMessageConverter());
        factory.setBatchListener(true);
        factory.setBatchSize(10);
        factory.setConsumerBatchEnabled(true);
        factory.setReceiveTimeout(1000L);
        log.info("[RabbitMqConfig] 批量 Listener Container 配置完成: batchSize=10");
        return factory;
    }
}
