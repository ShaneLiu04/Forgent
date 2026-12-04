package com.simon.agentcraft.mq.consumer;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.rabbitmq.client.Channel;
import com.simon.agentcraft.mq.MessageConsumer;
import com.simon.agentcraft.mq.MessageProducer;
import com.simon.agentcraft.mq.RabbitMqConfig;
import com.simon.agentcraft.techblog.entity.TechBlogArticle;
import com.simon.agentcraft.techblog.crawl.TechBlogCrawlService;
import com.simon.agentcraft.techblog.service.TechBlogArticleService;
import com.simon.agentcraft.techblog.tool.ContentFetchTool;
import com.simon.agentcraft.techblog.tool.model.FetchedContent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.*;

/**
 * TechBlogHub 抓取消费者
 * <p>
 * 监听 techblog.crawl.queue，调用 ContentFetchTool 进行博客正文抓取。
 * 支持批量处理（batch size=10），使用独立线程池。
 * </p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TechBlogCrawlConsumer extends MessageConsumer {

    private final ContentFetchTool contentFetchTool;
    private final TechBlogArticleService articleService;
    private final TechBlogCrawlService techBlogCrawlService;
    private final MessageProducer messageProducer;

    /** 独立线程池：core=3, max=10, queue=50, ArrayBlockingQueue */
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(
            3, 10, 60L, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(50),
            new ThreadPoolExecutor.CallerRunsPolicy()
    );

    @Override
    protected String getQueueName() {
        return RabbitMqConfig.QUEUE_TECHBLOG_CRAWL;
    }

    /**
     * 批量监听 TechBlogHub 抓取队列（手动 ACK）
     */
    @RabbitListener(queues = RabbitMqConfig.QUEUE_TECHBLOG_CRAWL, containerFactory = "batchListenerContainerFactory")
    public void onBatchMessage(List<Message> messages, Channel channel) throws IOException {
        log.info("[TechBlogCrawlConsumer] 批量收到 {} 条抓取消息", messages.size());

        var futures = messages.stream()
                .map(message -> executor.submit(() -> {
                    try {
                        String bodyStr = new String(message.getBody());
                        JSONObject messageBody = JSON.parseObject(bodyStr);
                        processMessage(messageBody);
                    } catch (Exception e) {
                        log.error("[TechBlogCrawlConsumer] 单条消息处理失败: err={}", e.getMessage(), e);
                    }
                }))
                .toList();

        // 等待所有批量任务完成
        for (Future<?> future : futures) {
            try {
                future.get(5, TimeUnit.MINUTES);
            } catch (Exception e) {
                log.error("[TechBlogCrawlConsumer] 批量任务等待异常: err={}", e.getMessage());
            }
        }

        // 批量 ACK（最后一个 deliveryTag 可以批量确认前面所有消息）
        if (!messages.isEmpty()) {
            long lastDeliveryTag = messages.get(messages.size() - 1).getMessageProperties().getDeliveryTag();
            channel.basicAck(lastDeliveryTag, true);
            log.info("[TechBlogCrawlConsumer] 批量 ACK 完成: count={}", messages.size());
        }
    }

    @Override
    protected void processMessage(JSONObject messageBody) {
        String sourceUrl = messageBody.getString("sourceUrl");
        String sourceType = messageBody.getString("sourceType");
        String taskId = messageBody.getString("taskId");
        Long articleId = messageBody.getLong("articleId");
        Boolean autoTranslate = messageBody.getBoolean("autoTranslate");

        if (sourceUrl == null || sourceType == null) {
            log.error("[TechBlogCrawlConsumer] 消息参数缺失: sourceUrl={}, sourceType={}", sourceUrl, sourceType);
            throw new IllegalArgumentException("sourceUrl 和 sourceType 不能为空");
        }

        log.info("[TechBlogCrawlConsumer] 开始抓取: url={}, sourceType={}, articleId={}", sourceUrl, sourceType, articleId);

        try {
            // 调用 ContentFetchTool 抓取正文
            FetchedContent content = contentFetchTool.fetch(sourceUrl, sourceType);

            if (articleId != null) {
                // 更新文章记录
                TechBlogArticle article = articleService.getById(articleId);
                if (article != null) {
                    article.setTitleEn(content.getTitle());
                    article.setAuthor(content.getAuthor());
                    if (org.springframework.util.StringUtils.hasText(content.getPublishDate())) {
                        article.setPublishDate(parseDate(content.getPublishDate()));
                    }
                    article.setContentEn(content.getMarkdown());
                    article.setStatus("fetched");
                    articleService.updateById(article);
                    log.info("[TechBlogCrawlConsumer] 文章抓取并更新成功: articleId={}, title={}", articleId, content.getTitle());

                    // 继续执行加工和索引（Layer 3/4）
                    techBlogCrawlService.processArticle(article, Boolean.TRUE.equals(autoTranslate), null);
                    techBlogCrawlService.indexSingleArticle(article);
                    log.info("[TechBlogCrawlConsumer] 文章加工索引完成: articleId={}", articleId);
                } else {
                    log.warn("[TechBlogCrawlConsumer] 文章记录不存在: articleId={}", articleId);
                }
            } else {
                // 创建新文章记录
                TechBlogArticle article = new TechBlogArticle();
                article.setOriginalUrl(sourceUrl);
                article.setTitleEn(content.getTitle());
                article.setAuthor(content.getAuthor());
                if (org.springframework.util.StringUtils.hasText(content.getPublishDate())) {
                    article.setPublishDate(parseDate(content.getPublishDate()));
                }
                article.setContentEn(content.getMarkdown());
                article.setStatus("fetched");
                article.setCrawlTaskId(taskId);
                articleService.save(article);
                log.info("[TechBlogCrawlConsumer] 新建文章记录成功: articleId={}, title={}", article.getId(), content.getTitle());

                // 继续执行加工和索引
                techBlogCrawlService.processArticle(article, Boolean.TRUE.equals(autoTranslate), null);
                techBlogCrawlService.indexSingleArticle(article);
            }

        } catch (Exception e) {
            log.error("[TechBlogCrawlConsumer] 抓取失败: url={}, err={}", sourceUrl, e.getMessage(), e);
            // 更新文章状态为失败
            if (articleId != null) {
                try {
                    TechBlogArticle article = articleService.getById(articleId);
                    if (article != null) {
                        article.setStatus("failed");
                        article.setFailReason("Fetch 失败: " + e.getMessage());
                        articleService.updateById(article);
                    }
                } catch (Exception updateEx) {
                    log.warn("[TechBlogCrawlConsumer] 更新文章失败状态异常: articleId={}, err={}", articleId, updateEx.getMessage());
                }
            }
            throw new RuntimeException("TechBlogHub 抓取失败: " + e.getMessage(), e);
        }
    }

    private java.time.LocalDate parseDate(String date) {
        if (!org.springframework.util.StringUtils.hasText(date)) return null;
        try {
            return java.time.LocalDate.parse(date.substring(0, 10), java.time.format.DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (Exception e) {
            return null;
        }
    }
}
