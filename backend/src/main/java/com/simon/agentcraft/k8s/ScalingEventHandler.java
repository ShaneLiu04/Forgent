package com.simon.agentcraft.k8s;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.LivenessState;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 扩缩容事件处理器
 * <p>监听 K8s 生命周期事件（通过 Downward API 环境变量或 PreStop Hook），
 * 在 Pod 缩容前执行优雅停机：保存状态、断开连接、平滑迁移。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScalingEventHandler {

    private final ApplicationEventPublisher eventPublisher;
    private final RedisTemplate<String, Object> redisTemplate;

    @Value("${POD_NAME:unknown}")
    private String podName;

    @Value("${POD_NAMESPACE:default}")
    private String podNamespace;

    @Value("${K8S_NODE_NAME:unknown}")
    private String nodeName;

    @Value("${graceful.shutdown.timeout:30}")
    private int shutdownTimeoutSeconds;

    /**
     * 应用启动完成后记录 Pod 信息
     */
    public void onApplicationReady() {
        log.info("[ScalingEventHandler] Pod 启动就绪: podName={}, namespace={}, node={}",
                podName, podNamespace, nodeName);
    }

    /**
     * 监听 K8s 优雅停机信号（PreStop Hook 触发或 SIGTERM）
     * <p>1. 将自身标记为不可用，停止接收新流量</p>
     * <p>2. 将运行中状态持久化到共享内存总线</p>
     * <p>3. 等待活跃请求处理完毕</p>
     */
    @PreDestroy
    public void onGracefulShutdown() {
        log.info("[ScalingEventHandler] 收到停机信号，开始优雅停机: podName={}", podName);

        // 1. 标记应用为不接受新流量（Readiness 变为 BROKEN）
        AvailabilityChangeEvent.publish(eventPublisher, this, ReadinessState.REFUSING_TRAFFIC);
        log.info("[ScalingEventHandler] 已标记 Readiness=REFUSING_TRAFFIC，停止接收新流量");

        // 2. 将当前 Pod 的本地状态持久化到 Redis
        try {
            String stateKey = "agentcraft:pod:state:" + podName;
            Map<String, Object> state = new HashMap<>();
            state.put("podName", podName);
            state.put("namespace", podNamespace);
            state.put("nodeName", nodeName);
            state.put("shutdownTime", System.currentTimeMillis());
            state.put("status", "SHUTTING_DOWN");
            redisTemplate.opsForHash().putAll(stateKey, state);
            redisTemplate.expire(stateKey, Duration.ofMinutes(10));
            log.info("[ScalingEventHandler] Pod 状态已持久化到 Redis: key={}", stateKey);
        } catch (Exception e) {
            log.error("[ScalingEventHandler] 状态持久化失败: {}", e.getMessage());
        }

        // 3. 等待活跃请求完成（最大等待 shutdownTimeoutSeconds 秒）
        log.info("[ScalingEventHandler] 等待活跃请求处理完成，最大等待 {} 秒...", shutdownTimeoutSeconds);
        try {
            TimeUnit.SECONDS.sleep(Math.min(shutdownTimeoutSeconds, 10));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("[ScalingEventHandler] 优雅停机等待被中断");
        }

        // 4. 标记 Liveness=BROKEN（触发 K8s 加速重建，但此时流量已切走）
        AvailabilityChangeEvent.publish(eventPublisher, this, LivenessState.BROKEN);
        log.info("[ScalingEventHandler] 优雅停机完成: podName={}", podName);
    }

    /**
     * 监听 Liveness 状态变化（用于调试和日志记录）
     */
    @EventListener
    public void onLivenessChange(AvailabilityChangeEvent<LivenessState> event) {
        log.info("[ScalingEventHandler] Liveness 状态变化: {} -> {}", podName, event.getState());
    }

    /**
     * 监听 Readiness 状态变化（用于调试和日志记录）
     */
    @EventListener
    public void onReadinessChange(AvailabilityChangeEvent<ReadinessState> event) {
        log.info("[ScalingEventHandler] Readiness 状态变化: {} -> {}", podName, event.getState());
    }

    /**
     * 模拟缩容场景：保存状态、断开连接、平滑迁移
     * <p>供外部调用或测试使用。</p>
     */
    public void simulateScaleDown() {
        log.info("[ScalingEventHandler] 模拟缩容流程开始: podName={}", podName);
        onGracefulShutdown();
    }
}
