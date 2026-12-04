package com.simon.agentcraft.llm.resilience;

import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.timelimiter.TimeLimiter;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * ResilientChatModel 单元测试
 * <p>验证熔断、限流、隔离触发时的降级行为，以及正常调用时的透传行为。</p>
 */
class ResilientChatModelTest {

    private ChatModel delegate;
    private CircuitBreaker circuitBreaker;
    private RateLimiter rateLimiter;
    private Bulkhead bulkhead;
    private TimeLimiter timeLimiter;
    private ScheduledExecutorService scheduler;
    private ResilientChatModel resilientChatModel;

    @BeforeEach
    void setUp() {
        delegate = mock(ChatModel.class);
        circuitBreaker = CircuitBreaker.ofDefaults("test-cb");
        rateLimiter = RateLimiter.of("test-rl", RateLimiterConfig.custom()
                .limitForPeriod(100)
                .limitRefreshPeriod(Duration.ofSeconds(1))
                .timeoutDuration(Duration.ZERO)
                .build());
        bulkhead = Bulkhead.of("test-bh", BulkheadConfig.custom()
                .maxConcurrentCalls(10)
                .build());
        timeLimiter = TimeLimiter.of("test-tl", TimeLimiterConfig.custom()
                .timeoutDuration(Duration.ofSeconds(5))
                .build());
        scheduler = Executors.newSingleThreadScheduledExecutor();
        resilientChatModel = new ResilientChatModel(delegate, circuitBreaker, rateLimiter, bulkhead, timeLimiter, scheduler);
    }

    @Test
    void callReturnsDelegateResultWhenHealthy() {
        ChatResponse expected = new ChatResponse(List.of(new Generation(new AssistantMessage("hello"))));
        when(delegate.call(any(Prompt.class))).thenReturn(expected);

        ChatResponse actual = resilientChatModel.call(new Prompt("hi"));

        assertThat(actual).isEqualTo(expected);
    }

    @Test
    void callReturnsFallbackWhenDelegateThrows() {
        when(delegate.call(any(Prompt.class))).thenThrow(new RuntimeException("模型异常"));

        ChatResponse fallback = resilientChatModel.call(new Prompt("hi"));

        assertThat(fallback.getResults()).hasSize(1);
        assertThat(fallback.getResult().getOutput().getText()).contains("LLM 调用超时");
    }

    @Test
    void streamReturnsFallbackWhenCircuitBreakerOpen() {
        // 强制熔断器进入 OPEN 状态
        circuitBreaker.transitionToOpenState();
        when(delegate.stream(any(Prompt.class))).thenReturn(Flux.just(
                new ChatResponse(List.of(new Generation(new AssistantMessage("ignored"))))));

        Flux<ChatResponse> flux = resilientChatModel.stream(new Prompt("hi"));

        StepVerifier.create(flux)
                .assertNext(r -> assertThat(r.getResult().getOutput().getText())
                        .contains("服务繁忙"))
                .verifyComplete();
    }

    @Test
    void streamEmitsDelegateEventsWhenHealthy() {
        ChatResponse response = new ChatResponse(List.of(new Generation(new AssistantMessage("ok"))));
        when(delegate.stream(any(Prompt.class))).thenReturn(Flux.just(response));

        Flux<ChatResponse> flux = resilientChatModel.stream(new Prompt("hi"));

        StepVerifier.create(flux)
                .expectNext(response)
                .verifyComplete();
    }
}
