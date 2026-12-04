package com.simon.agentcraft.negotiation;

import com.simon.agentcraft.metrics.MetricsService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 协商指标收集
 * <p>
 * 使用 Micrometer 记录协商过程的各项指标，包括：
 * <ul>
 *   <li>协商启动次数</li>
 *   <li>平均协商时长</li>
 *   <li>共识率（所有 Agent 一致同意的比例）</li>
 *   <li>重新协商率（首次协商失败的比例）</li>
 *   <li>协商超时次数</li>
 *   <li>协商失败次数</li>
 * </ul>
 * 指标前缀统一为 {@code negotiation.}，便于 Prometheus 聚合与 Grafana 大盘展示。
 * </p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NegotiationMetrics {

    private final MeterRegistry meterRegistry;
    private final MetricsService metricsService;

    /** 协商时长累计（用于计算平均协商时长） */
    private final Map<String, Long> durationAccumulator = new ConcurrentHashMap<>();
    /** 协商成功次数累计 */
    private final Map<String, Integer> successAccumulator = new ConcurrentHashMap<>();
    /** 协商总次数累计 */
    private final Map<String, Integer> totalAccumulator = new ConcurrentHashMap<>();

    // ==================== 指标常量 ====================

    /** 协商启动次数 */
    public static final String NEGOTIATION_STARTED = "negotiation.started.total";
    /** 协商解决次数（含超时后解决） */
    public static final String NEGOTIATION_RESOLVED = "negotiation.resolved.total";
    /** 协商失败次数（无获胜者） */
    public static final String NEGOTIATION_FAILED = "negotiation.failed.total";
    /** 协商超时次数 */
    public static final String NEGOTIATION_TIMEOUT = "negotiation.timeout.total";
    /** 协商时长（Timer） */
    public static final String NEGOTIATION_DURATION = "negotiation.duration.seconds";
    /** 共识率（Gauge 辅助，通过计数器分桶记录） */
    public static final String NEGOTIATION_CONSENSUS_RATE = "negotiation.consensus.rate";
    /** 重新协商次数（首次失败后重试） */
    public static final String NEGOTIATION_RENEGOTIATION = "negotiation.renegotiation.total";

    // ==================== 指标记录方法 ====================

    /**
     * 记录协商启动
     *
     * @param type 协商类型（CONTRACT_NET / VOTING）
     */
    public void incrementNegotiationStarted(String type) {
        metricsService.increment(NEGOTIATION_STARTED, "type", type);
        totalAccumulator.merge(type, 1, Integer::sum);
    }

    /**
     * 记录协商解决
     *
     * @param type 协商类型
     */
    public void incrementNegotiationResolved(String type) {
        metricsService.increment(NEGOTIATION_RESOLVED, "type", type);
    }

    /**
     * 记录协商失败
     *
     * @param negotiationId 协商会话 ID
     */
    public void incrementNegotiationFailed(String negotiationId) {
        metricsService.increment(NEGOTIATION_FAILED);
        log.warn("[NegotiationMetrics] 协商失败: negotiationId={}", negotiationId);
    }

    /**
     * 记录协商超时
     *
     * @param negotiationId 协商会话 ID
     */
    public void incrementNegotiationTimeout(String negotiationId) {
        metricsService.increment(NEGOTIATION_TIMEOUT);
        log.warn("[NegotiationMetrics] 协商超时: negotiationId={}", negotiationId);
    }

    /**
     * 记录重新协商
     *
     * @param negotiationId 协商会话 ID
     */
    public void incrementRenegotiation(String negotiationId) {
        metricsService.increment(NEGOTIATION_RENEGOTIATION);
        log.info("[NegotiationMetrics] 重新协商: negotiationId={}", negotiationId);
    }

    /**
     * 记录协商时长
     *
     * @param negotiationId 协商会话 ID
     * @param durationMs    耗时（毫秒）
     */
    public void recordNegotiationDuration(String negotiationId, long durationMs) {
        if (durationMs < 0) return;
        durationAccumulator.merge("total", durationMs, Long::sum);
        try {
            Timer.builder(NEGOTIATION_DURATION)
                    .register(meterRegistry)
                    .record(durationMs, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            log.warn("[NegotiationMetrics] 记录协商时长失败: negotiationId={}", negotiationId, e);
        }
    }

    /**
     * 记录共识率
     *
     * @param type         协商类型
     * @param consensusRate 共识率（0.0 ~ 1.0）
     */
    public void recordConsensusRate(String type, double consensusRate) {
        String bucket = consensusBucket(consensusRate);
        metricsService.increment(NEGOTIATION_CONSENSUS_RATE, "type", type, "bucket", bucket);
        if (consensusRate >= 1.0) {
            successAccumulator.merge(type, 1, Integer::sum);
        }
    }

    /**
     * 获取平均协商时长（毫秒）
     *
     * @return 平均协商时长
     */
    public double getAverageDurationMs() {
        long totalDuration = durationAccumulator.values().stream().mapToLong(Long::longValue).sum();
        int totalCount = totalAccumulator.values().stream().mapToInt(Integer::intValue).sum();
        return totalCount > 0 ? (double) totalDuration / totalCount : 0.0;
    }

    /**
     * 获取整体共识率
     *
     * @return 共识率（0.0 ~ 1.0）
     */
    public double getOverallConsensusRate() {
        int totalSuccess = successAccumulator.values().stream().mapToInt(Integer::intValue).sum();
        int totalCount = totalAccumulator.values().stream().mapToInt(Integer::intValue).sum();
        return totalCount > 0 ? (double) totalSuccess / totalCount : 0.0;
    }

    /**
     * 共识率分桶标签
     */
    private String consensusBucket(double rate) {
        if (rate >= 1.0) return "1.0";
        if (rate >= 0.8) return "0.8-1.0";
        if (rate >= 0.5) return "0.5-0.8";
        return "<0.5";
    }
}
