package com.simon.agentcraft.rl;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * 强化学习状态向量
 *
 * <p>定义状态空间：当前任务上下文、历史成功率、Agent 状态、工具可用性。</p>
 * <p>状态会被离散化为决策表的索引，保证策略可解释性。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class State {

    /** 任务类型（离散特征） */
    private String taskType;

    /** 当前步骤索引 */
    private int currentStepIndex;

    /** 总步骤数 */
    private int totalSteps;

    /** 已用 Token 比例 */
    private double tokenUsageRatio;

    /** 已用时间比例 */
    private double timeUsageRatio;

    /** 历史成功率（最近10次任务的平均成功率） */
    private double historicalSuccessRate;

    /** 当前可用工具列表 */
    private List<String> availableTools;

    /** 工具可用性掩码（1=可用，0=不可用） */
    private Map<String, Boolean> toolAvailability;

    /** 是否已触发重规划 */
    private boolean hasReplanned;

    /** 是否已触发安全检查 */
    private boolean hasSafetyTriggered;

    /** 用户反馈评分（最近平均，1-5，0表示无反馈） */
    private double avgUserRating;

    /** 当前步骤优先级 */
    private String stepPriority;

    /**
     * 将连续状态离散化为决策表签名键
     *
     * @return 离散化状态签名，用于决策表索引
     */
    public String toSignature() {
        StringBuilder sb = new StringBuilder();
        sb.append(taskType != null ? taskType : "UNKNOWN").append("#");
        sb.append(discreteStepProgress()).append("#");
        sb.append(discreteRatio(tokenUsageRatio)).append("#");
        sb.append(discreteRatio(timeUsageRatio)).append("#");
        sb.append(discreteSuccessRate(historicalSuccessRate)).append("#");
        sb.append(hasReplanned ? "1" : "0").append("#");
        sb.append(hasSafetyTriggered ? "1" : "0").append("#");
        sb.append(discreteRating(avgUserRating)).append("#");
        sb.append(stepPriority != null ? stepPriority : "MEDIUM");
        return sb.toString();
    }

    /**
     * 步骤进度离散化：起始/中间/末尾
     */
    private String discreteStepProgress() {
        if (totalSteps <= 0) return "START";
        double ratio = (double) currentStepIndex / totalSteps;
        if (ratio < 0.33) return "START";
        if (ratio < 0.66) return "MIDDLE";
        return "END";
    }

    /**
     * 比例值离散化：低/中/高/超限
     */
    private String discreteRatio(double ratio) {
        if (ratio < 0.3) return "LOW";
        if (ratio < 0.6) return "MEDIUM";
        if (ratio < 1.0) return "HIGH";
        return "EXCEEDED";
    }

    /**
     * 成功率离散化
     */
    private String discreteSuccessRate(double rate) {
        if (rate < 0.3) return "LOW";
        if (rate < 0.7) return "MEDIUM";
        return "HIGH";
    }

    /**
     * 评分离散化
     */
    private String discreteRating(double rating) {
        if (rating <= 0) return "NONE";
        if (rating < 3) return "POOR";
        if (rating < 4) return "FAIR";
        return "GOOD";
    }

    /**
     * 获取状态向量维度（用于日志和调试）
     */
    public double[] toVector() {
        return new double[]{
                currentStepIndex,
                totalSteps,
                tokenUsageRatio,
                timeUsageRatio,
                historicalSuccessRate,
                hasReplanned ? 1.0 : 0.0,
                hasSafetyTriggered ? 1.0 : 0.0,
                avgUserRating
        };
    }
}
