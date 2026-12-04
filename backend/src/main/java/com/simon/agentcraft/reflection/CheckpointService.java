package com.simon.agentcraft.reflection;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Checkpoint Service：检查点服务
 *
 * <p>在 Craft 执行的关键节点介入，评估当前成果是否满足继续执行的条件。</p>
 *
 * <p>触发条件：</p>
 * <ul>
 *   <li>计划中的 checkpoint 步骤（Auto-Planner 预设）</li>
 *   <li>步骤输出质量分数 < 0.6</li>
 *   <li>预算消耗 > 50% 但进度 < 30%</li>
 *   <li>Agent 输出与预期严重偏离</li>
 *   <li>用户主动请求检查</li>
 * </ul>
 */
@Slf4j
@Service
public class CheckpointService {

    /**
     * 执行检查点评估
     *
     * @param stepId       当前步骤ID
     * @param stepOutput   步骤输出
     * @param plan         整体计划
     * @param budgetUsed   已用预算
     * @param budgetTotal  总预算
     * @return 检查点结果
     */
    public CheckResult evaluate(String stepId, String stepOutput,
                                 com.simon.agentcraft.entity.CraftTask plan,
                                 Map<String, Object> budgetUsed,
                                 Map<String, Object> budgetTotal) {

        log.info("[CheckpointService] 评估检查点: stepId={}", stepId);

        // 维度 1: 步骤完成度
        double completeness = evaluateCompleteness(stepId, plan);

        // 维度 2: 质量阈值
        double quality = evaluateQuality(stepOutput);

        // 维度 3: 预算健康度
        double budgetHealth = evaluateBudgetHealth(budgetUsed, budgetTotal);

        // 维度 4: 风险识别
        String riskLevel = evaluateRisk(stepId, plan, budgetHealth);

        // 综合决策
        Decision decision = makeDecision(completeness, quality, budgetHealth, riskLevel);

        CheckResult result = new CheckResult();
        result.setStepId(stepId);
        result.setCompleteness(completeness);
        result.setQuality(quality);
        result.setBudgetHealth(budgetHealth);
        result.setRiskLevel(riskLevel);
        result.setDecision(decision);
        result.setReason(buildReason(completeness, quality, budgetHealth, riskLevel));
        result.setRecommendations(buildRecommendations(decision, stepId, plan));

        log.info("[CheckpointService] 检查点结果: stepId={} decision={} quality={} budget={}",
                stepId, decision, quality, budgetHealth);

        return result;
    }

    // ==================== 评估维度 ====================

    private double evaluateCompleteness(String stepId, com.simon.agentcraft.entity.CraftTask plan) {
        var step = findStepById(plan, stepId);
        if (step == null) return 0.0;

        // 检查步骤是否覆盖了其定义中的所有要求
        // 简化：基于步骤名称和描述的长度作为完成度指标
        String desc = step.getDescription();
        return Math.min(1.0, desc.length() / 100.0);
    }

    private double evaluateQuality(String output) {
        if (output == null || output.isBlank()) return 0.0;

        // 质量评估：输出长度、结构化程度、关键信息密度
        int length = output.length();
        boolean hasStructure = output.contains("#") || output.contains("##") || output.contains("-") || output.contains("|");
        boolean hasSources = output.contains("来源") || output.contains("引用") || output.contains("[1]");

        double score = 0.5;
        if (length > 200) score += 0.2;
        if (hasStructure) score += 0.15;
        if (hasSources) score += 0.15;

        return Math.min(1.0, score);
    }

    private double evaluateBudgetHealth(Map<String, Object> used, Map<String, Object> total) {
        int usedTokens = (Integer) used.getOrDefault("tokens", 0);
        int totalTokens = (Integer) total.getOrDefault("tokens", 1);
        int usedTime = (Integer) used.getOrDefault("timeMs", 0);
        int totalTime = (Integer) total.getOrDefault("timeMs", 1);

        double tokenRatio = (double) usedTokens / totalTokens;
        double timeRatio = (double) usedTime / totalTime;

        return 1.0 - Math.max(tokenRatio, timeRatio);
    }

    private String evaluateRisk(String stepId, com.simon.agentcraft.entity.CraftTask plan, double budgetHealth) {
        if (budgetHealth < 0.2) return "HIGH";
        if (budgetHealth < 0.5) return "MEDIUM";
        return "LOW";
    }

    // ==================== 决策矩阵 ====================

    private Decision makeDecision(double completeness, double quality, double budgetHealth, String riskLevel) {
        // 通过阈值: 完成度 >= 0.8, 质量 >= 0.6, 预算 >= 0.2
        boolean complete = completeness >= 0.8;
        boolean qualityOk = quality >= 0.6;
        boolean budgetOk = budgetHealth >= 0.2;
        boolean riskLow = "LOW".equals(riskLevel);

        if (!complete) return Decision.FAIL; // 未完成
        if (!qualityOk && budgetOk) return Decision.FAIL; // 质量不足但预算充足，重试
        if (!budgetOk && qualityOk) return Decision.HUMAN; // 预算紧张但质量好，人工确认
        if (!riskLow) return Decision.HUMAN; // 风险高，人工确认
        if (complete && qualityOk && budgetOk) return Decision.PASS; // 全部通过
        return Decision.FAIL;
    }

    private String buildReason(double completeness, double quality, double budgetHealth, String riskLevel) {
        StringBuilder sb = new StringBuilder();
        sb.append("完成度=").append(String.format("%.0f%%", completeness * 100));
        sb.append(", 质量=").append(String.format("%.0f%%", quality * 100));
        sb.append(", 预算健康度=").append(String.format("%.0f%%", budgetHealth * 100));
        sb.append(", 风险=").append(riskLevel);
        return sb.toString();
    }

    private List<String> buildRecommendations(Decision decision, String stepId, com.simon.agentcraft.entity.CraftTask plan) {
        List<String> recs = new ArrayList<>();
        switch (decision) {
            case PASS -> recs.add("继续执行下一步骤");
            case FAIL -> {
                recs.add("重新执行当前步骤，优化输出质量");
                recs.add("检查是否遗漏了步骤定义中的要求");
            }
            case HUMAN -> {
                recs.add("当前进度正常，但预算紧张，建议确认是否继续");
                recs.add("或缩小后续步骤的范围以控制预算");
            }
        }
        return recs;
    }

    private com.simon.agentcraft.entity.CraftTask.Step findStepById(com.simon.agentcraft.entity.CraftTask plan, String stepId) {
        return plan.getSteps().stream()
                .filter(s -> s.getId().equals(stepId))
                .findFirst()
                .orElse(null);
    }

    // ==================== 内部类 ====================

    @Data
    public static class CheckResult {
        private String stepId;
        private double completeness;
        private double quality;
        private double budgetHealth;
        private String riskLevel;
        private Decision decision;
        private String reason;
        private List<String> recommendations;
        private String humanQuestion; // 需要人类确认时的问题
        private String nextAction;
    }

    public enum Decision {
        PASS,   // 通过，继续执行
        FAIL,   // 不通过，要求重试
        HUMAN   // 需要人类确认
    }
}
