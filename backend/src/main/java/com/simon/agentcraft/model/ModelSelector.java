package com.simon.agentcraft.model;

import com.simon.agentcraft.abtest.ExperimentRouter;
import com.simon.agentcraft.abtest.entity.AbExperimentVariant;
import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.service.LlmCostTrackingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 模型选择器
 *
 * <p>综合多维度因素为每个任务选择最优模型：</p>
 * <ul>
 *   <li>任务复杂度（{@link TaskComplexityAnalyzer}）</li>
 *   <li>当前系统负载（CPU / 内存）</li>
 *   <li>模型可用性（{@link ModelRegistry} 健康检查）</li>
 *   <li>成本预算（{@link LlmCostTrackingService}）</li>
 *   <li>A/B 实验（{@link ExperimentRouter}）</li>
 * </ul>
 *
 * <p>当预算紧张时，自动降级到更便宜的模型；当首选模型不可用时，自动降级到下一个层级。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ModelSelector {

    private final TaskComplexityAnalyzer complexityAnalyzer;
    private final ModelRegistry modelRegistry;
    private final ExperimentRouter experimentRouter;
    private final LlmCostTrackingService costTrackingService;

    /** A/B 实验类型：模型实验 */
    private static final String AB_EXPERIMENT_TYPE = "model";

    /** 预算使用率阈值：超过 80% 视为紧张 */
    private static final BigDecimal BUDGET_TIGHT_THRESHOLD = new BigDecimal("0.80");

    /** 系统负载阈值：超过 80% 视为高负载 */
    private static final double SYSTEM_LOAD_THRESHOLD = 0.80;

    /**
     * 为指定任务选择最优模型
     *
     * @param userId      用户ID（用于 A/B 实验与预算检查）
     * @param type        任务类型
     * @param description 任务描述
     * @param streaming   是否使用流式输出
     * @return 选中的模型配置
     */
    public ModelConfig selectModel(String userId, CraftTask.TaskType type, String description, boolean streaming) {
        // 1. 分析任务复杂度
        ModelTier targetTier = complexityAnalyzer.analyze(description);
        if (type != null) {
            // 任务类型作为辅助校验
            ModelTier typeTier = complexityAnalyzer.analyzeByTaskType(type);
            targetTier = combineTiers(targetTier, typeTier);
        }
        log.info("[ModelSelector] 任务复杂度分析: targetTier={}", targetTier);

        // 2. 检查 A/B 实验
        ModelConfig abModel = checkABExperiment(userId);
        if (abModel != null) {
            log.info("[ModelSelector] 命中 A/B 实验模型: modelName={}", abModel.getModelName());
            return abModel;
        }

        // 3. 检查系统负载
        boolean highLoad = isSystemLoadHigh();
        if (highLoad) {
            log.warn("[ModelSelector] 系统负载较高，尝试降级模型");
            targetTier = targetTier.nextLowerTier() != null ? targetTier.nextLowerTier() : targetTier;
        }

        // 4. 检查预算紧张情况
        boolean budgetTight = isBudgetTight(userId);
        if (budgetTight) {
            log.warn("[ModelSelector] 预算紧张，尝试降级到更便宜模型");
            targetTier = targetTier.nextLowerTier() != null ? targetTier.nextLowerTier() : targetTier;
        }

        // 5. 按 tier 过滤可用模型
        ModelTier finalTier = targetTier;
        List<ModelConfig> candidates = modelRegistry.getAvailableModels().stream()
                .filter(m -> m.getTier() == finalTier)
                .filter(m -> !streaming || Boolean.TRUE.equals(m.getStreamingEnabled()))
                .sorted(Comparator.comparing(ModelConfig::getCostPer1kInput))
                .toList();

        // 6. 若目标 tier 无可用模型，逐级降级
        if (candidates.isEmpty()) {
            candidates = fallbackByTier(targetTier, streaming);
        }

        if (candidates.isEmpty()) {
            log.error("[ModelSelector] 无可用模型，回退到默认配置");
            return buildDefaultModelConfig();
        }

        // 7. 成本优先：在候选模型中选择最便宜的（预算紧张时）或默认选第一个
        ModelConfig selected = budgetTight
                ? candidates.get(0) // 最便宜
                : candidates.get(0); // 默认选第一个（可按性能排序扩展）

        log.info("[ModelSelector] 最终选择模型: modelName={} tier={} costPer1kInput={} streaming={}",
                selected.getModelName(), selected.getTier(), selected.getCostPer1kInput(), streaming);
        return selected;
    }

    /**
     * 简化的模型选择（无 userId 场景）
     */
    public ModelConfig selectModel(CraftTask.TaskType type, String description, boolean streaming) {
        return selectModel(null, type, description, streaming);
    }

    // ==================== 私有辅助方法 ====================

    /**
     * 检查 A/B 实验，若命中则返回实验模型配置
     */
    private ModelConfig checkABExperiment(String userId) {
        if (userId == null || userId.isBlank()) {
            return null;
        }
        try {
            AbExperimentVariant variant = experimentRouter.assign(userId, AB_EXPERIMENT_TYPE);
            if (variant == null || variant.getModelName() == null || variant.getModelName().isBlank()) {
                return null;
            }
            // 从注册表中查找实验模型
            return modelRegistry.getModel(variant.getModelName());
        } catch (Exception e) {
            log.warn("[ModelSelector] A/B 实验查询失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 检查系统负载是否过高
     */
    private boolean isSystemLoadHigh() {
        try {
            Runtime runtime = Runtime.getRuntime();
            long maxMemory = runtime.maxMemory();
            long usedMemory = runtime.totalMemory() - runtime.freeMemory();
            double memoryUsage = maxMemory > 0 ? (double) usedMemory / maxMemory : 0;

            return memoryUsage > SYSTEM_LOAD_THRESHOLD || currentCpuLoad() > SYSTEM_LOAD_THRESHOLD;
        } catch (Exception e) {
            log.warn("[ModelSelector] 系统负载检测失败: {}", e.getMessage());
            return false;
        }
    }

    /**
     * 当前 CPU 使用率（0~1）。优先取整机 CPU 负载，不可用时退化为 1 分钟平均负载 / 核数；都不可用返回 0。
     */
    static double currentCpuLoad() {
        java.lang.management.OperatingSystemMXBean os = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
        if (os instanceof com.sun.management.OperatingSystemMXBean sunOs) {
            double load = sunOs.getCpuLoad();
            if (load >= 0) {
                return load;
            }
        }
        double avg = os.getSystemLoadAverage();
        int cpus = Math.max(1, os.getAvailableProcessors());
        return avg >= 0 ? Math.min(1.0, avg / cpus) : 0.0;
    }

    /**
     * 检查用户预算是否紧张
     */
    private boolean isBudgetTight(String userId) {
        if (userId == null || userId.isBlank()) {
            return false;
        }
        try {
            Long uid = Long.valueOf(userId);
            boolean ok = costTrackingService.checkBudget(uid);
            if (!ok) {
                return true; // 已超预算
            }
            // 检查使用率是否接近阈值
            Map<String, Object> report = costTrackingService.getMonthlyReport(uid,
                    java.time.LocalDate.now().getYear(), java.time.LocalDate.now().getMonthValue());
            if (report != null && report.get("totalCost") instanceof BigDecimal totalCost) {
                // 这里简化处理：假设默认预算 100 元
                BigDecimal budget = new BigDecimal("100");
                BigDecimal usageRate = totalCost.divide(budget, 4, java.math.RoundingMode.HALF_UP);
                return usageRate.compareTo(BUDGET_TIGHT_THRESHOLD) >= 0;
            }
            return false;
        } catch (Exception e) {
            log.warn("[ModelSelector] 预算检查失败: {}", e.getMessage());
            return false;
        }
    }

    /**
     * 当目标 tier 无可用模型时，逐级降级查找
     */
    private List<ModelConfig> fallbackByTier(ModelTier targetTier, boolean streaming) {
        List<ModelConfig> candidates = java.util.Collections.emptyList();
        ModelTier current = targetTier;
        while (current != null && candidates.isEmpty()) {
            current = current.nextLowerTier();
            if (current != null) {
                ModelTier tier = current;
                candidates = modelRegistry.getAvailableModels().stream()
                        .filter(m -> m.getTier() == tier)
                        .filter(m -> !streaming || Boolean.TRUE.equals(m.getStreamingEnabled()))
                        .sorted(Comparator.comparing(ModelConfig::getCostPer1kInput))
                        .toList();
            }
        }
        return candidates;
    }

    /**
     * 合并两个 tier 分析结果，取更高者
     */
    private ModelTier combineTiers(ModelTier a, ModelTier b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.getPriority() >= b.getPriority() ? a : b;
    }

    /**
     * 构建默认模型配置（兜底）
     */
    private ModelConfig buildDefaultModelConfig() {
        ModelConfig config = new ModelConfig();
        config.setModelName("qwen-plus");
        config.setTier(ModelTier.TIER_2);
        config.setTemperature(0.7);
        config.setMaxTokens(4096);
        config.setCostPer1kInput(new BigDecimal("0.002"));
        config.setCostPer1kOutput(new BigDecimal("0.006"));
        return config;
    }
}
