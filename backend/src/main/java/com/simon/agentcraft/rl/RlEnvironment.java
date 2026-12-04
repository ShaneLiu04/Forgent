package com.simon.agentcraft.rl;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.simon.agentcraft.craft.CraftEngine;
import com.simon.agentcraft.entity.CraftTask;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 强化学习环境（RL Environment）
 *
 * <p>定义状态空间和动作空间，负责状态转换与奖励计算。</p>
 * <p>每个 Craft 任务对应一个环境实例，环境维护该任务的完整状态历史。</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "agentcraft.rl", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class RlEnvironment {

    private final RewardModel rewardModel;

    /** 每个 Craft 的环境状态缓存（craftId -> 环境状态） */
    private final Map<String, EnvironmentState> envStates = new ConcurrentHashMap<>();

    /** 全局历史成功率统计（最近 100 次任务） */
    private final AtomicInteger totalTasks = new AtomicInteger(0);
    private final AtomicInteger successTasks = new AtomicInteger(0);

    /**
     * 获取当前状态向量（使用 Craft ID）
     *
     * @param craftId Craft ID
     * @param task    当前任务
     * @return 状态向量
     */
    public State getCurrentState(String craftId, CraftTask task) {
        if (task == null) {
            return State.builder()
                    .taskType("UNKNOWN")
                    .historicalSuccessRate(getHistoricalSuccessRate())
                    .build();
        }

        EnvironmentState envState = envStates.get(craftId);

        // 计算已用比例
        double tokenUsageRatio = calculateTokenUsageRatio(task);
        double timeUsageRatio = calculateTimeUsageRatio(task);

        State state = State.builder()
                .taskType(task.getTaskType() != null ? task.getTaskType().name() : "GENERIC")
                .currentStepIndex(task.getCurrentStep() != null ? task.getSteps().indexOf(task.getCurrentStep()) : 0)
                .totalSteps(task.getSteps() != null ? task.getSteps().size() : 1)
                .tokenUsageRatio(tokenUsageRatio)
                .timeUsageRatio(timeUsageRatio)
                .historicalSuccessRate(getHistoricalSuccessRate())
                .availableTools(getAvailableTools(task))
                .toolAvailability(getToolAvailability(task))
                .hasReplanned(envState != null && envState.isHasReplanned())
                .hasSafetyTriggered(envState != null && envState.isHasSafetyTriggered())
                .avgUserRating(getAvgUserRating(craftId))
                .stepPriority(getCurrentStepPriority(task))
                .build();

        log.debug("[RlEnvironment] 状态生成: craftId={}, signature={}, tokenRatio={}, timeRatio={}",
                craftId, state.toSignature(), tokenUsageRatio, timeUsageRatio);
        return state;
    }


    /**
     * 执行动作，返回奖励和下一状态
     *
     * @param craftId Craft ID
     * @param action  执行动作
     * @return 包含奖励和下一状态的结果
     */
    public StepResult applyAction(String craftId, Action action, CraftTask task) {
        EnvironmentState envState = envStates.computeIfAbsent(craftId, k -> new EnvironmentState());
        envState.recordAction(action);

        // 更新环境状态
        updateEnvironmentState(envState, action);

        // 获取下一状态（使用统一的 craftId）
        State nextState = getCurrentState(craftId, task);

        log.info("[RlEnvironment] 动作执行: craftId={}, action={}, toolCount={}",
                craftId, action.getType(), envState.getToolUsageCount());

        return new StepResult(0.0, nextState, false); // 即时奖励在 Check 阶段通过 calculateReward 计算
    }

    /**
     * 计算奖励（在 Check 阶段调用）
     *
     * @param result Craft 执行结果
     * @return 奖励值
     */
    public double calculateReward(CraftEngine.CraftResult result) {
        if (result == null || result.getMetadata() == null) {
            log.warn("[RlEnvironment] 结果或元数据为空，返回默认负奖励");
            return -5.0;
        }

        double reward = 0.0;

        // 成功完成：+10
        Boolean success = (Boolean) result.getMetadata().get("success");
        if (Boolean.TRUE.equals(success)) {
            reward += 10.0;
            successTasks.incrementAndGet();
        }
        // 任务失败：-5
        else if (Boolean.FALSE.equals(success)) {
            reward -= 5.0;
        }

        totalTasks.incrementAndGet();

        // 使用更少工具：+2
        Integer toolsUsed = parseInt(result.getMetadata().get("toolsUsed"));
        Integer toolsPlanned = parseInt(result.getMetadata().get("toolsPlanned"));
        if (toolsUsed != null && toolsPlanned != null && toolsUsed < toolsPlanned) {
            reward += 2.0;
        }

        // 更快完成：+1 * (1 - 耗时比例)
        Double timeRatio = parseDouble(result.getMetadata().get("timeUsageRatio"));
        if (timeRatio != null && timeRatio < 1.0) {
            reward += 1.0 * (1.0 - timeRatio);
        }

        // 用户反馈好：+5
        Double userRating = parseDouble(result.getMetadata().get("userRating"));
        if (userRating != null && userRating >= 4.0) {
            reward += 5.0;
        }
        // 用户反馈差：-3
        else if (userRating != null && userRating <= 2.0) {
            reward -= 3.0;
        }

        // 超出预算：-10
        Boolean budgetExceeded = (Boolean) result.getMetadata().get("budgetExceeded");
        if (Boolean.TRUE.equals(budgetExceeded)) {
            reward -= 10.0;
        }

        log.info("[RlEnvironment] 奖励计算: reward={}, success={}, userRating={}",
                reward, success, userRating);
        return reward;
    }

    /**
     * 标记任务结束并清理环境状态
     *
     * @param craftId Craft ID
     */
    public void terminateEpisode(String craftId) {
        EnvironmentState removed = envStates.remove(craftId);
        if (removed != null) {
            log.info("[RlEnvironment] 任务结束，清理环境状态: craftId={}, totalActions={}",
                    craftId, removed.getTotalActions());
        }
    }

    /**
     * 记录安全审查触发
     *
     * @param craftId Craft ID
     */
    public void recordSafetyTrigger(String craftId) {
        EnvironmentState envState = envStates.computeIfAbsent(craftId, k -> new EnvironmentState());
        envState.setHasSafetyTriggered(true);
        log.warn("[RlEnvironment] 安全审查触发: craftId={}", craftId);
    }

    /**
     * 记录重规划事件
     *
     * @param craftId Craft ID
     */
    public void recordReplan(String craftId) {
        EnvironmentState envState = envStates.computeIfAbsent(craftId, k -> new EnvironmentState());
        envState.setHasReplanned(true);
        log.info("[RlEnvironment] 重规划记录: craftId={}", craftId);
    }

    // ==================== 内部辅助方法 ====================

    private double calculateTokenUsageRatio(CraftTask task) {
        if (task.getEstimatedBudget() == null || task.getActualBudget() == null) {
            return 0.0;
        }
        int estimated = parseInt(task.getEstimatedBudget().get("estimatedTokens"));
        int actual = parseInt(task.getActualBudget().get("actualTokens"));
        if (estimated <= 0) return 0.0;
        return Math.min((double) actual / estimated, 2.0);
    }

    private double calculateTimeUsageRatio(CraftTask task) {
        if (task.getEstimatedBudget() == null || task.getActualBudget() == null) {
            return 0.0;
        }
        int estimated = parseInt(task.getEstimatedBudget().get("estimatedTimeMs"));
        int actual = parseInt(task.getActualBudget().get("actualTimeMs"));
        if (estimated <= 0) return 0.0;
        return Math.min((double) actual / estimated, 2.0);
    }

    private double getHistoricalSuccessRate() {
        int total = totalTasks.get();
        if (total == 0) return 0.5; // 默认中性值
        return Math.min((double) successTasks.get() / total, 1.0);
    }

    private List<String> getAvailableTools(CraftTask task) {
        if (task.getCurrentStep() == null || task.getCurrentStep().getTools() == null) {
            return List.of();
        }
        return task.getCurrentStep().getTools();
    }

    private String getCurrentStepPriority(CraftTask task) {
        if (task.getCurrentStep() == null || task.getCurrentStep().getPriority() == null) {
            return "MEDIUM";
        }
        return task.getCurrentStep().getPriority().name();
    }

    private double getAvgUserRating(String craftId) {
        // TODO: 从反馈缓存中获取，简化实现返回 0（表示无反馈）
        return 0.0;
    }

    private Map<String, Boolean> getToolAvailability(CraftTask task) {
        Map<String, Boolean> availability = new HashMap<>();
        if (task.getCurrentStep() != null && task.getCurrentStep().getTools() != null) {
            for (String tool : task.getCurrentStep().getTools()) {
                availability.put(tool, true);
            }
        }
        return availability;
    }

    private void updateEnvironmentState(EnvironmentState envState, Action action) {
        if (action.getType() == Action.ActionType.SELECT_TOOL && action.getParameter() != null) {
            envState.incrementToolUsage(action.getParameter());
        }
        envState.incrementTotalActions();
    }

    private Double parseDouble(Object value) {
        if (value == null) return null;
        if (value instanceof Number) return ((Number) value).doubleValue();
        try {
            return Double.parseDouble(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parseInt(Object value) {
        if (value == null) return null;
        if (value instanceof Number) return ((Number) value).intValue();
        try {
            return Integer.parseInt(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ==================== 内部类 ====================

    /**
     * 单步执行结果
     */
    public record StepResult(double reward, State nextState, boolean done) {
    }

    /**
     * 环境状态（内部状态机）
     */
    private static class EnvironmentState {
        private boolean hasReplanned = false;
        private boolean hasSafetyTriggered = false;
        private final Map<String, Integer> toolUsageCount = new ConcurrentHashMap<>();
        private int totalActions = 0;

        public boolean isHasReplanned() { return hasReplanned; }
        public void setHasReplanned(boolean v) { this.hasReplanned = v; }

        public boolean isHasSafetyTriggered() { return hasSafetyTriggered; }
        public void setHasSafetyTriggered(boolean v) { this.hasSafetyTriggered = v; }

        public void incrementToolUsage(String tool) {
            toolUsageCount.merge(tool, 1, Integer::sum);
        }

        public int getToolUsageCount() {
            return toolUsageCount.values().stream().mapToInt(Integer::intValue).sum();
        }

        public int getTotalActions() { return totalActions; }
        public void incrementTotalActions() { totalActions++; }

        public void recordAction(Action action) {
            incrementTotalActions();
        }
    }
}
