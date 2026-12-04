package com.simon.agentcraft.abtest.vo;

import lombok.Data;

import java.util.Map;

/**
 * A/B 实验聚合指标 VO
 *
 * <p>包含按 variant 聚合的响应时间、fallback 率、反馈分布等指标。</p>
 */
@Data
public class AbExperimentMetricsVO {

    private Long experimentId;

    /** variantId -> {impressionCount, avgResponseTimeMs, p95ResponseTimeMs, fallbackCount, fallbackRate} */
    private Map<Long, Map<String, Object>> latencyMetrics;

    /** variantId -> {positive, negative, positiveRate} */
    private Map<Long, Map<String, Object>> feedbackDistribution;
}
