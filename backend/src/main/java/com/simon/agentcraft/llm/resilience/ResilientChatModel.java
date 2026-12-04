package com.simon.agentcraft.llm.resilience;

import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import io.github.resilience4j.reactor.bulkhead.operator.BulkheadOperator;
import io.github.resilience4j.reactor.circuitbreaker.operator.CircuitBreakerOperator;
import io.github.resilience4j.reactor.ratelimiter.operator.RateLimiterOperator;
import io.github.resilience4j.timelimiter.TimeLimiter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Supplier;

/**
 * 带韧性保护的 ChatModel 装饰器
 *
 * <p>对底层 {@link ChatModel} 的同步调用（{@link #call(Prompt)}）与流式调用（{@link #stream(Prompt)}）
 * 分别应用熔断、限流、隔离与超时策略。当韧性规则触发时，返回降级响应或抛出业务异常，
 * 避免模型层故障向上扩散。</p>
 */
@Slf4j
public class ResilientChatModel implements ChatModel {

    public static final String FALLBACK_KEY = "agentcraft.fallback";
    public static final Duration DEFAULT_STREAM_IDLE_TIMEOUT = Duration.ofSeconds(60);

    private Duration streamIdleTimeout = DEFAULT_STREAM_IDLE_TIMEOUT;

    private final ChatModel delegate;
    private final CircuitBreaker circuitBreaker;
    private final RateLimiter rateLimiter;
    private final Bulkhead bulkhead;
    private final TimeLimiter timeLimiter;
    private final ScheduledExecutorService timeLimiterScheduler;

    public ResilientChatModel(ChatModel delegate,
                              CircuitBreaker circuitBreaker,
                              RateLimiter rateLimiter,
                              Bulkhead bulkhead,
                              TimeLimiter timeLimiter,
                              ScheduledExecutorService timeLimiterScheduler) {
        this.delegate = delegate;
        this.circuitBreaker = circuitBreaker;
        this.rateLimiter = rateLimiter;
        this.bulkhead = bulkhead;
        this.timeLimiter = timeLimiter;
        this.timeLimiterScheduler = timeLimiterScheduler;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        try {
            Supplier<CompletableFuture<ChatResponse>> futureSupplier = () ->
                    CompletableFuture.supplyAsync(() -> delegate.call(prompt), timeLimiterScheduler);
            Callable<ChatResponse> decorated = TimeLimiter.decorateFutureSupplier(timeLimiter, futureSupplier);
            decorated = Bulkhead.decorateCallable(bulkhead, decorated);
            decorated = RateLimiter.decorateCallable(rateLimiter, decorated);
            decorated = CircuitBreaker.decorateCallable(circuitBreaker, decorated);
            return decorated.call();
        } catch (CallNotPermittedException e) {
            log.warn("[ResilientChatModel] LLM 熔断器已打开，返回降级响应");
            return fallbackResponse("当前 LLM 服务繁忙，请稍后重试。");
        } catch (RequestNotPermitted e) {
            log.warn("[ResilientChatModel] LLM 限流触发");
            return fallbackResponse("请求过于频繁，请降低调用频率。");
        } catch (BulkheadFullException e) {
            log.warn("[ResilientChatModel] LLM 并发隔离已满");
            return fallbackResponse("当前并发请求过多，请稍后重试。");
        } catch (Exception e) {
            log.warn("[ResilientChatModel] LLM 调用超时或其他异常: {}", e.getMessage());
            return fallbackResponse("LLM 调用超时，请稍后重试。");
        }
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        Flux<ChatResponse> upstream = Flux.defer(() -> delegate.stream(prompt));

        return upstream
                // 空闲超时：上游长时间不出新 token 时断开，避免 SSE 连接与线程被永久占用
                .timeout(streamIdleTimeout)
                .transformDeferred(RateLimiterOperator.of(rateLimiter))
                .transformDeferred(BulkheadOperator.of(bulkhead))
                .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
                .onErrorResume(throwable -> {
                    if (throwable instanceof CallNotPermittedException) {
                        log.warn("[ResilientChatModel] 流式 LLM 熔断器已打开");
                        return Mono.just(fallbackResponse("当前 LLM 服务繁忙，请稍后重试。"));
                    }
                    if (throwable instanceof RequestNotPermitted) {
                        log.warn("[ResilientChatModel] 流式 LLM 限流触发");
                        return Mono.just(fallbackResponse("请求过于频繁，请降低调用频率。"));
                    }
                    if (throwable instanceof BulkheadFullException) {
                        log.warn("[ResilientChatModel] 流式 LLM 并发隔离已满");
                        return Mono.just(fallbackResponse("当前并发请求过多，请稍后重试。"));
                    }
                    log.warn("[ResilientChatModel] 流式 LLM 异常: {}", throwable.getMessage());
                    return Mono.just(fallbackResponse("LLM 流式生成异常，请稍后重试。"));
                });
    }

    public void setStreamIdleTimeout(Duration streamIdleTimeout) {
        this.streamIdleTimeout = streamIdleTimeout != null ? streamIdleTimeout : DEFAULT_STREAM_IDLE_TIMEOUT;
    }

    @Override
    public ChatOptions getDefaultOptions() {
        return delegate.getDefaultOptions();
    }

    /**
     * 构造降级响应，避免调用方直接收到异常。
     * <p>响应 metadata 带 {@link #FALLBACK_KEY}=true，编排层据此把它当作失败而非真实答案。</p>
     */
    private ChatResponse fallbackResponse(String text) {
        AssistantMessage message = new AssistantMessage(text);
        Generation generation = new Generation(message);
        ChatResponseMetadata metadata = ChatResponseMetadata.builder()
                .keyValue(FALLBACK_KEY, Boolean.TRUE)
                .build();
        return new ChatResponse(List.of(generation), metadata);
    }

    public static boolean isFallback(ChatResponse response) {
        return response != null && response.getMetadata() != null
                && Boolean.TRUE.equals(response.getMetadata().get(FALLBACK_KEY));
    }
}
