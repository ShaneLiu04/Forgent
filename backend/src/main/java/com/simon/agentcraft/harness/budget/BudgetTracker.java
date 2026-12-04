package com.simon.agentcraft.harness.budget;

import com.simon.agentcraft.harness.api.HarnessAction;
import com.simon.agentcraft.harness.api.HarnessContext;
import com.simon.agentcraft.harness.api.HarnessDecision;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 预算追踪器
 *
 * <p>跟踪 Craft 执行过程中的 Token、时间、调用次数消耗，并在超出阈值时触发告警或阻断。</p>
 */
@Slf4j
@Component
public class BudgetTracker {

    // craftId -> 已用预算
    private final Map<String, Map<String, Integer>> usageMap = new ConcurrentHashMap<>();

    /**
     * 记录资源消耗
     */
    public void consume(String craftId, String dimension, int amount) {
        usageMap.computeIfAbsent(craftId, k -> new ConcurrentHashMap<>())
                .merge(dimension, amount, Integer::sum);
    }

    /**
     * 获取已用预算
     */
    public Map<String, Integer> getUsage(String craftId) {
        return usageMap.getOrDefault(craftId, Map.of());
    }

    /**
     * 检查步骤级预算
     */
    public HarnessDecision checkStepBudget(HarnessContext context) {
        if (context.getCurrentStep() == null) {
            return HarnessDecision.allow("无步骤");
        }

        int tokenBudget = context.getCurrentStep().getTokenBudget();
        int timeBudget = context.getCurrentStep().getTimeBudget();
        if (tokenBudget <= 0 && timeBudget <= 0) {
            return HarnessDecision.allow("未设置步骤预算");
        }

        Map<String, Object> used = context.getBudgetUsed();
        int usedTokens = getInt(used, "tokens");
        int usedTime = getInt(used, "timeMs");

        double tokenRatio = tokenBudget > 0 ? (double) usedTokens / tokenBudget : 0;
        double timeRatio = timeBudget > 0 ? (double) usedTime / timeBudget : 0;

        if (tokenRatio >= 1.0 || timeRatio >= 1.0) {
            log.warn("[BudgetTracker] 步骤 {} 预算已耗尽: tokens={}/{} time={}/{}",
                    context.getCurrentStep().getName(), usedTokens, tokenBudget, usedTime, timeBudget);
            return HarnessDecision.degrade("步骤预算已耗尽，进入降级执行");
        }
        if (tokenRatio >= 0.8 || timeRatio >= 0.8) {
            return HarnessDecision.warn("步骤预算接近耗尽", "budget-warning");
        }
        return HarnessDecision.allow("预算充足");
    }

    /**
     * 检查 Craft 整体预算
     */
    public HarnessDecision checkCraftBudget(String craftId, Map<String, Object> budgetTotal,
                                             Map<String, Object> budgetUsed) {
        int totalTokens = getInt(budgetTotal, "tokens");
        int totalTime = getInt(budgetTotal, "timeMs");
        int usedTokens = getInt(budgetUsed, "tokens");
        int usedTime = getInt(budgetUsed, "timeMs");

        double tokenRatio = totalTokens > 0 ? (double) usedTokens / totalTokens : 0;
        double timeRatio = totalTime > 0 ? (double) usedTime / totalTime : 0;

        if (tokenRatio >= 1.0 || timeRatio >= 1.0) {
            log.warn("[BudgetTracker] Craft {} 总预算已耗尽", craftId);
            return HarnessDecision.block("总预算已耗尽，终止执行", "budget-exhausted");
        }
        if (tokenRatio >= 0.8 || timeRatio >= 0.8) {
            return HarnessDecision.warn("总预算接近耗尽", "budget-warning");
        }
        return HarnessDecision.allow("总预算充足");
    }

    /**
     * 清理预算记录
     */
    public void clear(String craftId) {
        usageMap.remove(craftId);
    }

    private int getInt(Map<String, Object> map, String key) {
        if (map == null) return 0;
        Object value = map.get(key);
        if (value instanceof Number n) {
            return n.intValue();
        }
        return 0;
    }
}
