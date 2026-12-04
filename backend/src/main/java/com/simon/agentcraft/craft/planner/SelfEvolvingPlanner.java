package com.simon.agentcraft.craft.planner;

import com.simon.agentcraft.craft.AutoPlanner;
import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.memory.MemoryRecallService;
import com.simon.agentcraft.memory.SharedMemoryBus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * Self-Evolving Planner：自适应规划器
 *
 * <p>继承并包装现有 {@link AutoPlanner}，在静态规划基础上增加自我进化能力：</p>
 * <ol>
 *   <li><b>历史效果分析</b>：查询 {@code qa_message} 和 Craft 执行结果，分析每个 Planner 决策的成功率</li>
 *   <li><b>Prompt 模板进化</b>：根据历史数据自动调整 Planner 的提示词模板，优化工具选择</li>
 *   <li><b>工具选择策略优化</b>：维护工具选择概率矩阵，根据任务类型自动推荐工具组合</li>
 *   <li><b>Planner 元数据版本</b>：每次进化后记录版本号、变更原因、效果对比</li>
 * </ol>
 *
 * <p>使用 {@link MemoryRecallService} 获取历史经验（Episodic Memory），将优化后的策略写入
 * {@code ProceduralMemory}（全局策略模板）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SelfEvolvingPlanner {

    private final AutoPlanner autoPlanner;
    private final PlannerMetricsCollector metricsCollector;
    private final MemoryRecallService memoryRecallService;
    private final SharedMemoryBus sharedMemoryBus;

    /** 当前 Planner 版本 */
    private final AtomicInteger currentVersion = new AtomicInteger(1);

    /** 工具选择概率矩阵：Map<taskType, Map<tool, weight>> */
    private final ConcurrentHashMap<String, Map<String, Double>> toolProbabilityMatrix = new ConcurrentHashMap<>();

    /** 动态 Prompt 模板缓存（按任务类型） */
    private final ConcurrentHashMap<String, String> dynamicPromptTemplates = new ConcurrentHashMap<>();

    /** 默认的进化后 Prompt 模板附加段 */
    private static final String DEFAULT_EVOLVED_PROMPT_HINT = "\n【进化提示】基于历史执行数据，以下工具组合对该类型任务效果最佳：";

    /**
     * 为目标制定执行计划（自适应版本）
     *
     * <p>先调用底层 AutoPlanner 生成基础计划，再根据历史经验进行工具选择和步骤优化。</p>
     */
    public CraftTask plan(String goal, Map<String, Object> budget) {
        long startTime = System.currentTimeMillis();
        CraftTask.TaskType taskType = classifyTaskType(goal);

        // ① 召回历史经验（Episodic Memory）
        List<String> historicalInsights = recallHistoricalInsights(goal, taskType);

        // ② 生成基础计划
        CraftTask plan = autoPlanner.plan(goal, budget);
        if (plan == null || plan.getSteps() == null) {
            log.warn("[SelfEvolvingPlanner] 底层规划器返回空计划");
            return plan;
        }

        // ③ 应用工具选择概率矩阵优化步骤
        optimizeSteps(plan, taskType);

        // ④ 将历史经验注入步骤描述（作为进化提示）
        injectEvolutionHints(plan, historicalInsights);

        long planTimeMs = System.currentTimeMillis() - startTime;
        log.info("[SelfEvolvingPlanner] 自适应规划完成: goal='{}', steps={}, timeMs={}, version={}",
                goal.substring(0, Math.min(40, goal.length())),
                plan.getSteps().size(), planTimeMs, currentVersion.get());

        // 记录指标（执行完成后由 CraftEngine 回调更新 success）
        metricsCollector.recordPlan(
                taskType != null ? taskType.name() : "GENERIC",
                plan.getSteps().size(),
                planTimeMs,
                true,  // 初步标记成功，实际结果由后续回调修正
                null
        );

        return plan;
    }

    /**
     * 动态调整计划（带自适应反馈）
     */
    public CraftTask adjust(CraftTask plan, String deviation, AutoPlanner.AdjustmentAction action) {
        long startTime = System.currentTimeMillis();
        CraftTask adjusted = autoPlanner.adjust(plan, deviation, action);

        // 记录调整事件
        String taskType = plan.getTaskType() != null ? plan.getTaskType().name() : "GENERIC";
        metricsCollector.recordStep(taskType, "ADJUST_" + action.name(), true, null);

        log.info("[SelfEvolvingPlanner] 自适应调整: action={}, deviation='{}', timeMs={}",
                action, deviation, System.currentTimeMillis() - startTime);
        return adjusted;
    }

    /**
     * 触发 Planner 进化（供 Scheduler 或手动调用）
     *
     * @param triggerReason 触发原因：SCHEDULED / MANUAL / THRESHOLD
     * @return 进化是否成功应用
     */
    public boolean evolve(String triggerReason) {
        int oldVersion = currentVersion.get();
        log.info("[SelfEvolvingPlanner] 开始进化: version={} -> ?, trigger={}", oldVersion, triggerReason);

        // ① 收集指标
        double globalSuccessRate = metricsCollector.getGlobalSuccessRate();
        Map<String, Double> toolMatrix = metricsCollector.getToolSuccessMatrix();
        Map<String, PlannerMetricsCollector.TaskTypeMetrics> metricsByType = metricsCollector.getMetricsByTaskType();

        // ② 更新工具概率矩阵
        updateToolProbabilityMatrix(toolMatrix, metricsByType);

        // ③ 生成进化后的 Prompt 模板
        StringBuilder changeSummary = new StringBuilder();
        StringBuilder changeDetails = new StringBuilder();
        for (Map.Entry<String, PlannerMetricsCollector.TaskTypeMetrics> entry : metricsByType.entrySet()) {
            String type = entry.getKey();
            PlannerMetricsCollector.TaskTypeMetrics m = entry.getValue();
            double rate = m.getSuccessRate();
            double avgTime = m.getAvgPlanTime();

            changeSummary.append(String.format("[%s] 成功率=%.2f%%, 平均耗时=%.0fms; ", type, rate * 100, avgTime));

            // 生成该类型的优化提示
            String optimizedHint = buildOptimizedPromptHint(type, m);
            dynamicPromptTemplates.put(type, optimizedHint);
            changeDetails.append(String.format("{\"type\":\"%s\",\"hint\":\"%s\"},", type, escapeJson(optimizedHint)));

            // 写入全局程序记忆（Procedural Memory）
            sharedMemoryBus.writeGlobalProceduralMemory(
                    "planner_strategy_" + type + "_v" + (oldVersion + 1),
                    Map.of("version", oldVersion + 1, "hint", optimizedHint, "successRate", rate)
            );
        }

        // ④ 版本升级
        int newVersion = oldVersion + 1;
        currentVersion.set(newVersion);

        // ⑤ 写入进化日志
        metricsCollector.writeEvolutionLog(
                String.valueOf(newVersion),
                String.valueOf(oldVersion),
                changeSummary.toString(),
                "{" + changeDetails + "}",
                triggerReason
        );

        // ⑥ 清空缓冲区，准备下一轮指标收集
        metricsCollector.flushBuffer();

        log.info("[SelfEvolvingPlanner] 进化完成: version={} -> {}, trigger={}", oldVersion, newVersion, triggerReason);
        return true;
    }

    /**
     * 回滚到上一版本（简单实现：从 Procedural Memory 读取历史策略）
     */
    public boolean rollback() {
        int current = currentVersion.get();
        if (current <= 1) {
            log.warn("[SelfEvolvingPlanner] 无法回滚，当前已是初始版本");
            return false;
        }
        // TODO: 从数据库读取上一版本策略并恢复
        log.info("[SelfEvolvingPlanner] 回滚到版本: {} -> {}", current, current - 1);
        currentVersion.decrementAndGet();
        return true;
    }

    /**
     * 获取当前版本
     */
    public int getCurrentVersion() {
        return currentVersion.get();
    }

    /**
     * 获取工具概率矩阵快照
     */
    public Map<String, Map<String, Double>> getToolProbabilityMatrix() {
        Map<String, Map<String, Double>> snapshot = new HashMap<>();
        for (Map.Entry<String, Map<String, Double>> entry : toolProbabilityMatrix.entrySet()) {
            snapshot.put(entry.getKey(), new HashMap<>(entry.getValue()));
        }
        return snapshot;
    }

    // ==================== 私有方法 ====================

    private List<String> recallHistoricalInsights(String goal, CraftTask.TaskType taskType) {
        try {
            String typeStr = taskType != null ? taskType.name() : "GENERIC";
            List<String> memories = memoryRecallService.recallUserMemory(null, goal, null);
            // 过滤与当前任务类型相关的经验
            return memories.stream()
                    .filter(m -> m.toLowerCase().contains(typeStr.toLowerCase()) ||
                            m.toLowerCase().contains("成功") || m.toLowerCase().contains("失败"))
                    .limit(3)
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.warn("[SelfEvolvingPlanner] 召回历史经验失败: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private void optimizeSteps(CraftTask plan, CraftTask.TaskType taskType) {
        String typeStr = taskType != null ? taskType.name() : "GENERIC";
        Map<String, Double> toolWeights = toolProbabilityMatrix.get(typeStr);
        if (toolWeights == null || toolWeights.isEmpty()) {
            return;
        }

        for (CraftTask.Step step : plan.getSteps()) {
            if (step.getTools() == null || step.getTools().isEmpty()) {
                continue;
            }
            // 根据工具成功率矩阵，对工具进行排序和筛选
            List<String> sortedTools = step.getTools().stream()
                    .sorted((a, b) -> {
                        double wa = toolWeights.getOrDefault(a, 0.5);
                        double wb = toolWeights.getOrDefault(b, 0.5);
                        return Double.compare(wb, wa); // 高成功率排前面
                    })
                    .collect(Collectors.toList());

            // 保留前 3 个工具，避免过度调用
            if (sortedTools.size() > 3) {
                sortedTools = sortedTools.subList(0, 3);
            }
            step.setTools(sortedTools);
        }
    }

    private void injectEvolutionHints(CraftTask plan, List<String> insights) {
        if (insights == null || insights.isEmpty()) {
            return;
        }
        String hint = String.join("\n", insights);
        for (CraftTask.Step step : plan.getSteps()) {
            if (step.isCheckpoint()) {
                // 在检查点步骤注入历史经验提示
                step.setDescription(step.getDescription() + "\n【历史经验】" + hint);
            }
        }
    }

    private String buildOptimizedPromptHint(String taskType, PlannerMetricsCollector.TaskTypeMetrics metrics) {
        Map<String, PlannerMetricsCollector.ToolStats> toolStats = metrics.getToolStats();
        if (toolStats.isEmpty()) {
            return "暂无工具优化建议";
        }
        StringBuilder sb = new StringBuilder(DEFAULT_EVOLVED_PROMPT_HINT);
        toolStats.entrySet().stream()
                .sorted((a, b) -> Double.compare(b.getValue().successRate(), a.getValue().successRate()))
                .limit(5)
                .forEach(e -> sb.append(String.format(" %s(%.0f%%)", e.getKey(), e.getValue().successRate() * 100)));
        return sb.toString();
    }

    private CraftTask.TaskType classifyTaskType(String goal) {
        String g = goal.toLowerCase();
        if (g.contains("报告") || g.contains("研究") || g.contains("调研")) return CraftTask.TaskType.RESEARCH_REPORT;
        if (g.contains("对比") || g.contains("比较") || g.contains("vs") || g.contains("区别")) return CraftTask.TaskType.COMPARATIVE_ANALYSIS;
        if (g.contains("代码") || g.contains("程序") || g.contains("开发") || g.contains("实现")) return CraftTask.TaskType.CODE_GENERATION;
        if (g.contains("数据") || g.contains("分析") || g.contains("统计") || g.contains("图表")) return CraftTask.TaskType.DATA_ANALYSIS;
        if (g.contains("文档") || g.contains("ppt") || g.contains("幻灯片") || g.contains("写作")) return CraftTask.TaskType.DOCUMENT_CREATION;
        if (g.contains("抓") || g.contains("博客") || g.contains("tech blog") || g.contains("crawl")) return CraftTask.TaskType.TECH_BLOG_CRAWL;
        return CraftTask.TaskType.GENERIC;
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }

    /**
     * 根据任务类型指标更新工具概率矩阵
     */
    private void updateToolProbabilityMatrix(Map<String, Double> toolMatrix,
                                             Map<String, PlannerMetricsCollector.TaskTypeMetrics> metricsByType) {
        for (Map.Entry<String, PlannerMetricsCollector.TaskTypeMetrics> entry : metricsByType.entrySet()) {
            String type = entry.getKey();
            PlannerMetricsCollector.TaskTypeMetrics metrics = entry.getValue();
            Map<String, Double> weights = new HashMap<>();
            for (Map.Entry<String, PlannerMetricsCollector.ToolStats> toolEntry : metrics.getToolStats().entrySet()) {
                String tool = toolEntry.getKey();
                double successRate = toolEntry.getValue().successRate();
                weights.put(tool, successRate);
            }
            if (weights.isEmpty() && toolMatrix != null) {
                weights.putAll(toolMatrix);
            }
            toolProbabilityMatrix.put(type, weights);
        }
    }
}
