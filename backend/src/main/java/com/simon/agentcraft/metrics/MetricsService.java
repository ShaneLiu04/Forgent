package com.simon.agentcraft.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 可观测性指标服务
 *
 * <p>统一封装 Micrometer 指标埋点，避免核心链路中散落计时器代码。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MetricsService {

    private final MeterRegistry meterRegistry;

    /** RAG 检索总耗时 */
    public static final String RAG_RETRIEVAL_DURATION = "rag.retrieval.duration";
    /** LLM 首 token 延迟 */
    public static final String LLM_FIRST_TOKEN_LATENCY = "llm.first_token.latency";
    /** LLM 完整生成耗时 */
    public static final String LLM_GENERATION_DURATION = "llm.generation.duration";
    /** Craft 单步骤执行耗时 */
    public static final String CRAFT_STEP_DURATION = "craft.step.duration";
    /** Craft 完整任务执行耗时 */
    public static final String CRAFT_EXECUTION_DURATION = "craft.execution.duration";
    /** 文档处理总耗时 */
    public static final String DOCUMENT_PROCESS_DURATION = "document.process.duration";
    /** RAG 反思校验次数 */
    public static final String RAG_REFLECTION_TOTAL = "rag.reflection.total";
    /** RAG 评测运行总耗时 */
    public static final String RAG_EVALUATION_RUN_DURATION = "rag.evaluation.run.duration";

    // ===== Loop Engineering 指标 =====
    /** Loop 迭代轮次统计 */
    public static final String LOOP_ROUND_TOTAL = "loop.round.total";
    /** Loop 判定耗时 */
    public static final String LOOP_EVALUATION_DURATION = "loop.evaluation.duration";
    /** Loop 触发的重规划次数 */
    public static final String LOOP_REPLAN_TOTAL = "loop.replan.total";

    // ===== Harness Engineering 指标 =====
    /** Harness 判定次数 */
    public static final String HARNESS_DECISION_TOTAL = "harness.decision.total";
    /** Harness 判定耗时 */
    public static final String HARNESS_EVALUATION_DURATION = "harness.evaluation.duration";

    // ===== OpenClaw 指标 =====
    /** OpenClaw 请求总数 */
    public static final String OPENCLAW_REQUEST_TOTAL = "openclaw.request.total";

    // ===== LLM 成本追踪指标 =====
    /** LLM Token 消耗总量 */
    public static final String LLM_TOKEN_USAGE = "llm.token.usage.total";
    /** LLM 成本累计 */
    public static final String LLM_COST_TOTAL = "llm.cost.total";
    /** LLM 预算超限次数 */
    public static final String LLM_BUDGET_EXCEEDED = "llm.budget.exceeded.total";

    /**
     * 记录一个耗时样本（毫秒）
     */
    public void record(String metricName, long millis, String... tags) {
        if (millis < 0) return;
        try {
            Timer.builder(metricName)
                    .tags(tags)
                    .register(meterRegistry)
                    .record(millis, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            log.warn("[MetricsService] 指标记录失败: {}", metricName, e);
        }
    }

    /**
     * 计数器累加指定数值
     */
    public void count(String metricName, double amount, String... tags) {
        try {
            meterRegistry.counter(metricName, tags).increment(amount);
        } catch (Exception e) {
            log.warn("[MetricsService] 计数器累加失败: {}", metricName, e);
        }
    }

    /**
     * 递增一个计数器
     */
    public void increment(String metricName, String... tags) {
        try {
            meterRegistry.counter(metricName, tags).increment();
        } catch (Exception e) {
            log.warn("[MetricsService] 计数器递增失败: {}", metricName, e);
        }
    }
}
