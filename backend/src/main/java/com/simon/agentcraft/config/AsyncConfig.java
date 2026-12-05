package com.simon.agentcraft.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 异步任务配置
 *
 * <p>为文档处理、LLM 流式回调等长时间任务提供独立的线程池，避免阻塞 Tomcat 工作线程，
 * 并提供线程名前缀、队列容量、优雅关闭等生产级参数。</p>
 */
@Slf4j
@Configuration
public class AsyncConfig {

    @Value("${async.document.core-pool-size:4}")
    private int documentCorePoolSize;

    @Value("${async.document.max-pool-size:10}")
    private int documentMaxPoolSize;

    @Value("${async.document.queue-capacity:100}")
    private int documentQueueCapacity;

    @Value("${async.techblog.core-pool-size:2}")
    private int techBlogCorePoolSize;

    @Value("${async.techblog.max-pool-size:6}")
    private int techBlogMaxPoolSize;

    @Value("${async.techblog.queue-capacity:50}")
    private int techBlogQueueCapacity;

    /**
     * 文档处理专用线程池
     *
     * <p>文档解析、切分、向量化、Milvus 写入均为 I/O 与 CPU 混合型长任务，
     * 使用独立线程池可防止大文件上传时拖垮应用响应。</p>
     */
    @Bean(name = "documentTaskExecutor")
    public ThreadPoolTaskExecutor documentTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(documentCorePoolSize);
        executor.setMaxPoolSize(documentMaxPoolSize);
        executor.setQueueCapacity(documentQueueCapacity);
        executor.setThreadNamePrefix("doc-process-");
        // 队列满时由调用线程自己执行，避免任务丢失，同时让上传接口自然反压
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(60);
        executor.initialize();
        log.info("[AsyncConfig] 文档处理线程池初始化完成: core={}, max={}, queue={}",
                documentCorePoolSize, documentMaxPoolSize, documentQueueCapacity);
        return executor;
    }

    /**
     * 外部回调/Agent 互操作专用线程池，避免占用 ForkJoinPool.commonPool。
     */
    @Bean(name = "callbackExecutor")
    public ThreadPoolTaskExecutor callbackExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("callback-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }

    /**
     * TechBlogHub 离线站点导出专用线程池
     */
    @Bean(name = "techBlogTaskExecutor")
    public ThreadPoolTaskExecutor techBlogTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(techBlogCorePoolSize);
        executor.setMaxPoolSize(techBlogMaxPoolSize);
        executor.setQueueCapacity(techBlogQueueCapacity);
        executor.setThreadNamePrefix("techblog-export-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(60);
        executor.initialize();
        log.info("[AsyncConfig] TechBlogHub 导出线程池初始化完成: core={}, max={}, queue={}",
                techBlogCorePoolSize, techBlogMaxPoolSize, techBlogQueueCapacity);
        return executor;
    }
}
