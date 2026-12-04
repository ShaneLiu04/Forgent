package com.simon.agentcraft.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * RAG 评测异步任务配置
 *
 * <p>为 RAG Evaluation Platform 的批量评测任务提供独立线程池，
 * 避免长时评测阻塞主请求处理线程。</p>
 */
@Slf4j
@Configuration
public class EvalAsyncConfig {

    /**
     * RAG 评测专用线程池
     */
    @Bean(name = "evalTaskExecutor")
    public ThreadPoolTaskExecutor evalTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("rag-eval-");
        // 队列满时由调用线程自己执行，避免任务丢失
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(60);
        executor.initialize();
        log.info("[EvalAsyncConfig] RAG 评测线程池初始化完成: core=2, max=4, queue=50");
        return executor;
    }
}
