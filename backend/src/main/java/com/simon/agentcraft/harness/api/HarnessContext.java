package com.simon.agentcraft.harness.api;

import com.simon.agentcraft.craft.CraftEngine;
import com.simon.agentcraft.entity.CraftTask;
import lombok.Builder;
import lombok.Data;

import java.util.HashMap;
import java.util.Map;

/**
 * Harness 执行上下文
 *
 * <p>承载一次 Harness 判定所需的全部信息，支持不同层级复用。</p>
 */
@Data
@Builder
public class HarnessContext {

    /** 关联的 Craft ID */
    private String craftId;

    /** 用户 ID */
    private String userId;

    /** 用户原始目标/问题 */
    private String goal;

    /** 切入层级 */
    private HarnessLevel level;

    /** 当前执行模式 */
    private CraftEngine.ExecutionMode mode;

    /** 执行计划（PRE_EXECUTION / PER_STEP 层级可用） */
    private CraftTask plan;

    /** 当前步骤（PER_STEP 层级可用） */
    private CraftTask.Step currentStep;

    /** 待检查的输入文本（PRE_INPUT 层级） */
    private String inputText;

    /** 待检查的输出文本（POST_OUTPUT 层级） */
    private String outputText;

    /** 已用预算 */
    @Builder.Default
    private Map<String, Object> budgetUsed = new HashMap<>();

    /** 总预算 */
    @Builder.Default
    private Map<String, Object> budgetTotal = new HashMap<>();

    /** 当前 Loop 轮次 */
    @Builder.Default
    private int loopRound = 0;

    /** 扩展属性 */
    @Builder.Default
    private Map<String, Object> attributes = new HashMap<>();

    public Object getAttribute(String key) {
        return attributes.get(key);
    }

    public void setAttribute(String key, Object value) {
        attributes.put(key, value);
    }

    public static HarnessContext forInput(String craftId, String userId, String goal, String inputText) {
        return HarnessContext.builder()
                .craftId(craftId)
                .userId(userId)
                .goal(goal)
                .level(HarnessLevel.PRE_INPUT)
                .inputText(inputText)
                .build();
    }

    public static HarnessContext forOutput(String craftId, String userId, String goal, String outputText) {
        return HarnessContext.builder()
                .craftId(craftId)
                .userId(userId)
                .goal(goal)
                .level(HarnessLevel.POST_OUTPUT)
                .outputText(outputText)
                .build();
    }

    public static HarnessContext forStep(String craftId, String userId, CraftTask plan, CraftTask.Step step,
                                          Map<String, Object> budgetUsed, Map<String, Object> budgetTotal) {
        return HarnessContext.builder()
                .craftId(craftId)
                .userId(userId)
                .goal(plan.getGoal())
                .level(HarnessLevel.PER_STEP)
                .plan(plan)
                .currentStep(step)
                .budgetUsed(budgetUsed != null ? budgetUsed : new HashMap<>())
                .budgetTotal(budgetTotal != null ? budgetTotal : new HashMap<>())
                .build();
    }
}
