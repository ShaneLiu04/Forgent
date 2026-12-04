package com.simon.agentcraft.llm.resilience;

import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.timelimiter.TimeLimiter;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * LLM 调用韧性配置
 *
 * <p>为 LLM 同步调用与流式调用提供熔断、限流、隔离与超时保护，
 * 避免单点模型故障拖垮整个系统。</p>
 */
@Slf4j
@Configuration
public class LlmResilienceConfig {

    public static final String LLM_CIRCUIT_BREAKER = "llmCircuitBreaker";
    public static final String LLM_RATE_LIMITER = "llmRateLimiter";
    public static final String LLM_BULKHEAD = "llmBulkhead";
    public static final String LLM_TIME_LIMITER = "llmTimeLimiter";

    @Bean(LLM_CIRCUIT_BREAKER)
    public CircuitBreaker llmCircuitBreaker(
            @Value("${llm.resilience.circuit-breaker.failure-rate-threshold:50}") float failureRateThreshold,
            @Value("${llm.resilience.circuit-breaker.slow-call-rate-threshold:80}") float slowCallRateThreshold,
            @Value("${llm.resilience.circuit-breaker.slow-call-duration-seconds:10}") int slowCallDurationSeconds,
            @Value("${llm.resilience.circuit-breaker.permitted-calls-in-half-open:3}") int permittedCallsInHalfOpen,
            @Value("${llm.resilience.circuit-breaker.wait-duration-open-seconds:30}") int waitDurationOpenSeconds,
            @Value("${llm.resilience.circuit-breaker.sliding-window-size:100}") int slidingWindowSize) {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                // 失败率阈值达到时打开熔断
                .failureRateThreshold(failureRateThreshold)
                // 慢调用比例阈值与慢调用时间阈值
                .slowCallRateThreshold(slowCallRateThreshold)
                .slowCallDurationThreshold(Duration.ofSeconds(slowCallDurationSeconds))
                // 半开状态允许的探测调用数
                .permittedNumberOfCallsInHalfOpenState(permittedCallsInHalfOpen)
                // 熔断后等待进入半开
                .waitDurationInOpenState(Duration.ofSeconds(waitDurationOpenSeconds))
                // 熔断器统计的滑动窗口
                .slidingWindowSize(slidingWindowSize)
                // 记录哪些异常视为失败
                .recordExceptions(Exception.class)
                .build();

        CircuitBreaker cb = CircuitBreaker.of(LLM_CIRCUIT_BREAKER, config);
        cb.getEventPublisher()
                .onStateTransition(event -> log.warn("[LLM CircuitBreaker] 状态变化: {}", event))
                .onError(event -> log.warn("[LLM CircuitBreaker] 调用失败: {}", event.getThrowable().getMessage()));
        return cb;
    }

    @Bean(LLM_RATE_LIMITER)
    public RateLimiter llmRateLimiter(
            @Value("${llm.resilience.rate-limiter.limit-for-period:10}") int limitForPeriod,
            @Value("${llm.resilience.rate-limiter.limit-refresh-period-seconds:1}") int limitRefreshPeriodSeconds,
            @Value("${llm.resilience.rate-limiter.timeout-duration-millis:1000}") int timeoutDurationMillis) {
        RateLimiterConfig config = RateLimiterConfig.custom()
                // 每个周期最多允许的调用次数
                .limitForPeriod(limitForPeriod)
                // 令牌刷新周期
                .limitRefreshPeriod(Duration.ofSeconds(limitRefreshPeriodSeconds))
                // 线程等待获取令牌的最大时间
                .timeoutDuration(Duration.ofMillis(timeoutDurationMillis))
                .build();
        return RateLimiter.of(LLM_RATE_LIMITER, config);
    }

    @Bean(LLM_BULKHEAD)
    public Bulkhead llmBulkhead(
            @Value("${llm.resilience.bulkhead.max-concurrent-calls:8}") int maxConcurrentCalls,
            @Value("${llm.resilience.bulkhead.max-wait-duration-millis:2000}") int maxWaitDurationMillis) {
        BulkheadConfig config = BulkheadConfig.custom()
                // 最大并发调用数
                .maxConcurrentCalls(maxConcurrentCalls)
                // 等待进入 bulkhead 的最大时间
                .maxWaitDuration(Duration.ofMillis(maxWaitDurationMillis))
                .build();
        return Bulkhead.of(LLM_BULKHEAD, config);
    }

    @Bean(LLM_TIME_LIMITER)
    public TimeLimiter llmTimeLimiter(
            @Value("${llm.resilience.time-limiter.timeout-duration-seconds:60}") int timeoutDurationSeconds) {
        TimeLimiterConfig config = TimeLimiterConfig.custom()
                // 同步调用最大等待时间
                .timeoutDuration(Duration.ofSeconds(timeoutDurationSeconds))
                .cancelRunningFuture(true)
                .build();
        return TimeLimiter.of(LLM_TIME_LIMITER, config);
    }
}
