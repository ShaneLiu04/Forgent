package com.simon.agentcraft.craft.planner;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.entity.QaMessage;
import com.simon.agentcraft.mapper.PlannerEvolutionLogMapper;
import com.simon.agentcraft.mapper.QaMessageMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * Planner 指标收集器
 *
 * <p>收集 AutoPlanner 执行指标：计划生成耗时、步骤成功率、Reviewer 评分、最终答案满意度。
 * 定期（或手动触发）将指标聚合后写入 {@link PlannerEvolutionLog}，供 {@link PlannerEvolutionScheduler}
 * 触发 Planner 进化决策。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PlannerMetricsCollector {

    private final QaMessageMapper qaMessageMapper;
    private final PlannerEvolutionLogMapper evolutionLogMapper;

    /** 内存中的实时指标缓冲区（按 taskType 聚合） */
    private final ConcurrentHashMap<String, TaskTypeMetrics> metricsBuffer = new ConcurrentHashMap<>();

    /** 全局成功/失败计数 */
    private final AtomicLong totalPlans = new AtomicLong(0);
    private final AtomicLong totalSuccesses = new AtomicLong(0);
    private final AtomicLong totalPlanTimeMs = new AtomicLong(0);

    /**
     * 记录一次计划生成事件
     *
     * @param taskType   任务类型
     * @param steps      生成的步骤数
     * @param planTimeMs 计划生成耗时（毫秒）
     * @param success    是否成功完成
     * @param userRating 用户反馈评分（1-5，null 表示未评）
     */
    public void recordPlan(String taskType, int steps, long planTimeMs, boolean success, Integer userRating) {
        String key = taskType != null ? taskType : "GENERIC";
        TaskTypeMetrics m = metricsBuffer.computeIfAbsent(key, k -> new TaskTypeMetrics());
        m.incrementPlan(steps, planTimeMs, success, userRating);
        totalPlans.incrementAndGet();
        if (success) {
            totalSuccesses.incrementAndGet();
        }
        totalPlanTimeMs.addAndGet(planTimeMs);
        log.debug("[PlannerMetricsCollector] 记录计划: taskType={}, steps={}, timeMs={}, success={}, rating={}",
                key, steps, planTimeMs, success, userRating);
    }

    /**
     * 记录一次步骤执行结果
     *
     * @param taskType 任务类型
     * @param stepName 步骤名称
     * @param success  是否成功
     * @param toolUsed 使用的工具
     */
    public void recordStep(String taskType, String stepName, boolean success, String toolUsed) {
        String key = taskType != null ? taskType : "GENERIC";
        TaskTypeMetrics m = metricsBuffer.computeIfAbsent(key, k -> new TaskTypeMetrics());
        m.incrementStep(stepName, success, toolUsed);
    }

    /**
     * 计算当前全局成功率
     */
    public double getGlobalSuccessRate() {
        long total = totalPlans.get();
        if (total == 0) {
            return 1.0;
        }
        return totalSuccesses.get() / (double) total;
    }

    /**
     * 计算当前平均计划生成耗时
     */
    public double getAvgPlanTimeMs() {
        long total = totalPlans.get();
        if (total == 0) {
            return 0.0;
        }
        return totalPlanTimeMs.get() / (double) total;
    }

    /**
     * 按任务类型聚合指标
     */
    public Map<String, TaskTypeMetrics> getMetricsByTaskType() {
        return new HashMap<>(metricsBuffer);
    }

    /**
     * 查询历史成功率（基于 qa_message 反馈）
     */
    public double queryHistoricalSuccessRate(int hours) {
        LocalDateTime since = LocalDateTime.now().minusHours(hours);
        List<QaMessage> messages = qaMessageMapper.selectList(
                new LambdaQueryWrapper<QaMessage>()
                        .ge(QaMessage::getCreateTime, since)
                        .isNotNull(QaMessage::getFeedback)
        );
        if (messages.isEmpty()) {
            return 1.0;
        }
        long positive = messages.stream().filter(m -> m.getFeedback() != null && m.getFeedback() > 0).count();
        return positive / (double) messages.size();
    }

    /**
     * 收集各工具的成功率矩阵
     *
     * @return Map<toolName, successRate>
     */
    public Map<String, Double> getToolSuccessMatrix() {
        Map<String, ToolStats> stats = new HashMap<>();
        for (TaskTypeMetrics m : metricsBuffer.values()) {
            for (Map.Entry<String, ToolStats> entry : m.toolStats.entrySet()) {
                stats.merge(entry.getKey(), entry.getValue(), ToolStats::merge);
            }
        }
        return stats.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        e -> e.getValue().successRate()
                ));
    }

    /**
     * 清空内存缓冲区（通常在指标聚合写入后调用）
     */
    public void flushBuffer() {
        metricsBuffer.clear();
        totalPlans.set(0);
        totalSuccesses.set(0);
        totalPlanTimeMs.set(0);
        log.info("[PlannerMetricsCollector] 指标缓冲区已清空");
    }

    /**
     * 写入进化日志（供 Scheduler 调用）
     */
    public void writeEvolutionLog(String version, String previousVersion, String changeSummary,
                                   String changeDetails, String triggerReason) {
        double rateBefore = getGlobalSuccessRate();
        long avgTime = (long) getAvgPlanTimeMs();

        PlannerEvolutionLog logEntry = new PlannerEvolutionLog();
        logEntry.setVersion(version);
        logEntry.setPreviousVersion(previousVersion);
        logEntry.setChangeSummary(changeSummary);
        logEntry.setChangeDetails(changeDetails);
        logEntry.setSuccessRateBefore(BigDecimal.valueOf(rateBefore).setScale(4, RoundingMode.HALF_UP));
        logEntry.setTriggerReason(triggerReason);
        logEntry.setStatus("EXPERIMENTAL");
        logEntry.setAvgPlanTimeDeltaMs((int) avgTime);
        logEntry.setEvolvedAt(LocalDateTime.now());

        evolutionLogMapper.insert(logEntry);
        log.info("[PlannerMetricsCollector] 写入进化日志: version={}, trigger={}", version, triggerReason);
    }

    // ==================== 内部类 ====================

    /**
     * 按任务类型聚合的指标
     */
    public static class TaskTypeMetrics {
        private final AtomicLong plans = new AtomicLong(0);
        private final AtomicLong successes = new AtomicLong(0);
        private final AtomicLong totalPlanTime = new AtomicLong(0);
        private final AtomicLong totalSteps = new AtomicLong(0);
        private final AtomicLong stepSuccesses = new AtomicLong(0);
        private final ConcurrentHashMap<String, ToolStats> toolStats = new ConcurrentHashMap<>();
        private final List<Integer> ratings = Collections.synchronizedList(new ArrayList<>());

        void incrementPlan(int steps, long planTimeMs, boolean success, Integer userRating) {
            plans.incrementAndGet();
            if (success) {
                successes.incrementAndGet();
            }
            totalPlanTime.addAndGet(planTimeMs);
            totalSteps.addAndGet(steps);
            if (userRating != null) {
                ratings.add(userRating);
            }
        }

        void incrementStep(String stepName, boolean success, String toolUsed) {
            if (toolUsed != null && !toolUsed.isBlank()) {
                toolStats.computeIfAbsent(toolUsed, k -> new ToolStats()).record(success);
            }
            totalSteps.incrementAndGet();
            if (success) {
                stepSuccesses.incrementAndGet();
            }
        }

        public long getPlans() { return plans.get(); }
        public long getSuccesses() { return successes.get(); }
        public long getTotalPlanTime() { return totalPlanTime.get(); }
        public double getSuccessRate() {
            long p = plans.get();
            return p == 0 ? 1.0 : successes.get() / (double) p;
        }
        public double getAvgPlanTime() {
            long p = plans.get();
            return p == 0 ? 0.0 : totalPlanTime.get() / (double) p;
        }
        public double getAvgRating() {
            if (ratings.isEmpty()) {
                return 0.0;
            }
            return ratings.stream().mapToInt(Integer::intValue).average().orElse(0.0);
        }
        public Map<String, ToolStats> getToolStats() { return new HashMap<>(toolStats); }
    }

    /**
     * 工具统计
     */
    public static class ToolStats {
        private final AtomicLong total = new AtomicLong(0);
        private final AtomicLong success = new AtomicLong(0);

        void record(boolean ok) {
            total.incrementAndGet();
            if (ok) {
                success.incrementAndGet();
            }
        }

        double successRate() {
            long t = total.get();
            return t == 0 ? 1.0 : success.get() / (double) t;
        }

        static ToolStats merge(ToolStats a, ToolStats b) {
            ToolStats m = new ToolStats();
            m.total.set(a.total.get() + b.total.get());
            m.success.set(a.success.get() + b.success.get());
            return m;
        }
    }
}
