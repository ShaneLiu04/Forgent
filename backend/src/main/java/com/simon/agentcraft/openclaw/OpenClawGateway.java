package com.simon.agentcraft.openclaw;

import com.simon.agentcraft.craft.CraftEngine;
import com.simon.agentcraft.harness.HarnessEngine;
import com.simon.agentcraft.harness.api.HarnessAction;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.openclaw.api.OpenClawEvent;
import com.simon.agentcraft.openclaw.api.OpenClawRequest;
import com.simon.agentcraft.openclaw.api.OpenClawResponse;
import com.simon.agentcraft.security.SafeUrlValidator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;

/**
 * OpenClaw 协议网关
 *
 * <p>负责接收外部 Agent/系统请求，转换为内部 Craft 任务，
 * 并对外提供事件订阅与回调能力。</p>
 */
@Slf4j
@Component
public class OpenClawGateway {

    private final CraftEngine craftEngine;
    private final HarnessEngine harnessEngine;
    private final MetricsService metricsService;
    private final RestTemplate restTemplate;

    public OpenClawGateway(CraftEngine craftEngine,
                           HarnessEngine harnessEngine,
                           MetricsService metricsService,
                           @Qualifier("safeRestTemplate") RestTemplate restTemplate) {
        this.craftEngine = craftEngine;
        this.harnessEngine = harnessEngine;
        this.metricsService = metricsService;
        this.restTemplate = restTemplate;
    }

    // 关联 ID -> 回调地址
    static final String EXTERNAL_USER_PREFIX = "openclaw:";

    private final Map<String, String> callbackRegistry = new ConcurrentHashMap<>();

    @Autowired(required = false)
    @Qualifier("callbackExecutor")
    private Executor callbackExecutor;

    /**
     * 提交 OpenClaw 任务
     */
    public OpenClawResponse submit(OpenClawRequest request) {
        String tempCraftId = generateCraftId(request);

        // 注册回调：回调地址由外部调用方决定，必须通过 SSRF 校验
        if (request.getCallbackUrl() != null && !request.getCallbackUrl().isBlank()) {
            try {
                SafeUrlValidator.validate(request.getCallbackUrl());
            } catch (SafeUrlValidator.UnsafeUrlException e) {
                return OpenClawResponse.builder()
                        .craftId(tempCraftId)
                        .status("REJECTED")
                        .reason("callbackUrl 不合法: " + e.getMessage())
                        .build();
            }
            callbackRegistry.put(request.getCorrelationId(), request.getCallbackUrl());
        }

        // 协议层 Harness：输入审查与能力校验
        HarnessDecision inputDecision = harnessEngine.evaluateInput(
                tempCraftId, request.getCallerId(), request.getGoal(), request.getGoal());
        if (inputDecision.getAction() == HarnessAction.BLOCK) {
            log.warn("[OpenClawGateway] 请求被拦截: caller={} reason={}",
                    request.getCallerId(), inputDecision.getReason());
            metricsService.increment(MetricsService.OPENCLAW_REQUEST_TOTAL,
                    "status", "blocked");
            emitEvent(request.getCorrelationId(), OpenClawEvent.builder()
                    .eventType("blocked")
                    .craftId(tempCraftId)
                    .correlationId(request.getCorrelationId())
                    .payload(Map.of("reason", inputDecision.getReason()))
                    .timestamp(System.currentTimeMillis())
                    .build());
            callbackRegistry.remove(request.getCorrelationId());
            return OpenClawResponse.builder()
                    .craftId(tempCraftId)
                    .status("BLOCKED")
                    .reason(inputDecision.getReason())
                    .build();
        }

        // 创建 SSE 发射器用于接收内部事件
        SseEmitter emitter = new SseEmitter(request.getTtlSeconds() * 1000L);

        // 外部调用方加命名空间，避免冒充站内数值型用户 ID 读取其长期记忆
        String finalCraftId;
        try {
            finalCraftId = craftEngine.execute(
                    EXTERNAL_USER_PREFIX + request.getCallerId(), request.getGoal(), request.getKbIds(), emitter);
        } catch (RuntimeException e) {
            callbackRegistry.remove(request.getCorrelationId());
            throw e;
        }

        String correlationId = request.getCorrelationId();
        emitter.onCompletion(() -> {
            try {
                log.info("[OpenClawGateway] Craft 完成: {}", finalCraftId);
                emitEvent(correlationId, OpenClawEvent.builder()
                        .eventType("done")
                        .craftId(finalCraftId)
                        .correlationId(correlationId)
                        .timestamp(System.currentTimeMillis())
                        .build());
            } finally {
                callbackRegistry.remove(correlationId);
            }
        });
        emitter.onTimeout(() -> {
            try {
                log.warn("[OpenClawGateway] Craft 超时: {}", finalCraftId);
                emitEvent(correlationId, OpenClawEvent.builder()
                        .eventType("timeout")
                        .craftId(finalCraftId)
                        .correlationId(correlationId)
                        .timestamp(System.currentTimeMillis())
                        .build());
            } finally {
                callbackRegistry.remove(correlationId);
            }
        });
        emitter.onError(e -> {
            try {
                log.error("[OpenClawGateway] Craft 异常: {}", finalCraftId, e);
                emitEvent(correlationId, OpenClawEvent.builder()
                        .eventType("error")
                        .craftId(finalCraftId)
                        .correlationId(correlationId)
                        .payload(Map.of("error", "任务执行失败，请查看服务端日志"))
                        .timestamp(System.currentTimeMillis())
                        .build());
            } finally {
                callbackRegistry.remove(correlationId);
            }
        });

        emitEvent(correlationId, OpenClawEvent.builder()
                .eventType("accepted")
                .craftId(finalCraftId)
                .correlationId(correlationId)
                .timestamp(System.currentTimeMillis())
                .build());

        metricsService.increment(MetricsService.OPENCLAW_REQUEST_TOTAL,
                "status", "accepted");

        return OpenClawResponse.builder()
                .craftId(finalCraftId)
                .status("ACCEPTED")
                .reason("任务已接受并异步执行")
                .metadata(Map.of(
                        "correlationId", request.getCorrelationId(),
                        "callbackUrl", request.getCallbackUrl() != null ? request.getCallbackUrl() : ""
                ))
                .build();
    }

    /**
     * 发送事件到订阅方
     */
    public void emitEvent(String correlationId, OpenClawEvent event) {
        String callbackUrl = callbackRegistry.get(correlationId);
        if (callbackUrl == null || callbackUrl.isBlank()) {
            return;
        }

        CompletableFuture.runAsync(() -> {
            try {
                // 发送前重新校验，缩小 DNS 重绑定窗口
                SafeUrlValidator.validate(callbackUrl);
                ResponseEntity<String> response = restTemplate.postForEntity(callbackUrl, event, String.class);
                log.info("[OpenClawGateway] 发送回调事件: correlationId={} event={} status={}",
                        correlationId, event.getEventType(), response.getStatusCode());
            } catch (Exception e) {
                log.error("[OpenClawGateway] 回调发送失败: correlationId={} callbackHost={}",
                        correlationId, hostOf(callbackUrl), e);
            }
        }, callbackExecutor != null ? callbackExecutor : ForkJoinPool.commonPool());
    }

    private static String hostOf(String url) {
        try {
            return java.net.URI.create(url).getHost();
        } catch (Exception e) {
            return "invalid-url";
        }
    }

    private String generateCraftId(OpenClawRequest request) {
        return "oc-" + System.currentTimeMillis() + "-" + request.getCallerId().hashCode();
    }
}
