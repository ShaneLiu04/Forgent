package com.simon.agentcraft.loop.api;

import com.simon.agentcraft.craft.CraftEngine;
import com.simon.agentcraft.entity.CraftTask;
import lombok.Builder;
import lombok.Data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Loop 执行上下文
 */
@Data
@Builder
public class LoopContext {

    /** Craft ID */
    private String craftId;

    /** 用户 ID */
    private String userId;

    /** 用户目标 */
    private String goal;

    /** 执行模式 */
    private CraftEngine.ExecutionMode mode;

    /** 当前执行计划 */
    private CraftTask plan;

    /** 最大循环轮次 */
    @Builder.Default
    private int maxRounds = 3;

    /** 当前轮次 */
    @Builder.Default
    private int currentRound = 0;

    /** 历史循环结果 */
    @Builder.Default
    private List<LoopOutcome> history = new ArrayList<>();

    /** 已用预算 */
    @Builder.Default
    private Map<String, Object> budgetUsed = new HashMap<>();

    /** 总预算 */
    @Builder.Default
    private Map<String, Object> budgetTotal = new HashMap<>();

    /** 当前步骤 ID（步骤级循环使用） */
    private String currentStepId;

    /** 扩展属性 */
    @Builder.Default
    private Map<String, Object> attributes = new HashMap<>();

    public void incrementRound() {
        this.currentRound++;
    }

    public void recordOutcome(LoopOutcome outcome) {
        this.history.add(outcome);
    }

    public boolean isExhausted() {
        return currentRound >= maxRounds;
    }

    public Object getAttribute(String key) {
        return attributes.get(key);
    }

    public void setAttribute(String key, Object value) {
        attributes.put(key, value);
    }
}
