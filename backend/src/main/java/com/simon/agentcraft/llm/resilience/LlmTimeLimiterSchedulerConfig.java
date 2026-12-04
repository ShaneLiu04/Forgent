package com.simon.agentcraft.llm.resilience;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

/**
 * LLM TimeLimiter 专用调度器
 */
@Configuration
public class LlmTimeLimiterSchedulerConfig {

    @Bean(name = "llmTimeLimiterScheduler", destroyMethod = "shutdown")
    public ScheduledExecutorService llmTimeLimiterScheduler() {
        return Executors.newScheduledThreadPool(4, r -> {
            Thread t = new Thread(r, "llm-time-limiter-");
            t.setDaemon(true);
            return t;
        });
    }
}
