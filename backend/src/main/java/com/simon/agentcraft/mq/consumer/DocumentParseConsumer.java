package com.simon.agentcraft.mq.consumer;

import com.alibaba.fastjson2.JSONObject;
import com.rabbitmq.client.Channel;
import com.simon.agentcraft.mq.MessageConsumer;
import com.simon.agentcraft.mq.RabbitMqConfig;
import com.simon.agentcraft.service.impl.DocumentProcessTask;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.*;

/**
 * 文档解析消费者
 * <p>
 * 监听 document.parse.queue，调用 DocumentProcessTask 进行文档解析。
 * 使用独立线程池（有界队列），支持并发去重（相同 documentId 不重复处理）。
 * </p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocumentParseConsumer extends MessageConsumer {

    private final DocumentProcessTask documentProcessTask;

    /** 独立线程池：core=5, max=20, queue=100, ArrayBlockingQueue */
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(
            5, 20, 60L, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(100),
            new ThreadPoolExecutor.CallerRunsPolicy()
    );

    /** 并发去重：正在处理的 documentId 集合 */
    private final Set<Long> processingIds = ConcurrentHashMap.newKeySet();

    @Override
    protected String getQueueName() {
        return RabbitMqConfig.QUEUE_DOCUMENT_PARSE;
    }

    /**
     * 监听文档解析队列（手动 ACK）
     */
    @RabbitListener(queues = RabbitMqConfig.QUEUE_DOCUMENT_PARSE, containerFactory = "rabbitListenerContainerFactory")
    public void onMessage(Message message, Channel channel) throws IOException {
        handleMessageWithRetry(message, channel);
    }

    @Override
    protected void processMessage(JSONObject messageBody) {
        Long documentId = messageBody.getLong("documentId");
        Long versionId = messageBody.getLong("versionId");
        Long userId = messageBody.getLong("userId");
        String fileUrl = messageBody.getString("fileUrl");

        if (documentId == null || versionId == null) {
            log.error("[DocumentParseConsumer] 消息参数缺失: documentId={}, versionId={}", documentId, versionId);
            throw new IllegalArgumentException("documentId 和 versionId 不能为空");
        }

        // 并发去重：相同 documentId 不重复处理
        if (!processingIds.add(documentId)) {
            log.warn("[DocumentParseConsumer] 文档 id={} 正在处理中，忽略重复任务", documentId);
            return;
        }

        try {
            log.info("[DocumentParseConsumer] 开始处理文档解析任务: documentId={}, versionId={}, userId={}",
                    documentId, versionId, userId);

            // 使用线程池执行实际解析任务（避免阻塞 MQ Listener 线程）
            Future<?> future = executor.submit(() -> {
                documentProcessTask.process(documentId, versionId);
            });

            // 等待任务完成（带超时，防止无限阻塞）
            future.get(30, TimeUnit.MINUTES);

            log.info("[DocumentParseConsumer] 文档解析任务完成: documentId={}, versionId={}", documentId, versionId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("文档解析任务被中断: documentId=" + documentId, e);
        } catch (ExecutionException e) {
            throw new RuntimeException("文档解析任务执行失败: documentId=" + documentId, e.getCause());
        } catch (TimeoutException e) {
            throw new RuntimeException("文档解析任务超时（30分钟）: documentId=" + documentId, e);
        } finally {
            processingIds.remove(documentId);
        }
    }
}
