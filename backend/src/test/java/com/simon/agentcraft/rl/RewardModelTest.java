package com.simon.agentcraft.rl;

import com.simon.agentcraft.craft.CraftEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * RewardModel 单元测试
 *
 * <p>测试奖励计算：基础奖励、效率奖励、质量奖励、安全奖励。</p>
 */
class RewardModelTest {

    private RewardModel rewardModel;

    @BeforeEach
    void setUp() {
        rewardModel = new RewardModel();
        // 手动初始化默认权重（@Value 在单元测试中不生效）
        // 使用反射或直接在测试中设置
    }

    @Test
    void shouldCalculatePositiveRewardForSuccess() {
        State state = createState(false);
        Action action = new Action(Action.ActionType.SELECT_TOOL, "web_search");
        CraftEngine.CraftResult result = createResult(true, 0.5, 4.5, false);

        double reward = rewardModel.calculate(state, action, result);

        // 成功 + 用户好评 + 来源覆盖 → 应为正值
        assertThat(reward).isPositive();
    }

    @Test
    void shouldCalculateNegativeRewardForFailure() {
        State state = createState(false);
        Action action = new Action(Action.ActionType.SELECT_TOOL, "web_search");
        CraftEngine.CraftResult result = createResult(false, 0.8, 1.0, true);

        double reward = rewardModel.calculate(state, action, result);

        // 失败 + 预算超限 + 用户差评 → 应为负值
        assertThat(reward).isNegative();
    }

    @Test
    void shouldPenalizeSafetyTrigger() {
        State state = createState(true); // 触发安全审查
        Action action = new Action(Action.ActionType.SELECT_TOOL, "web_search");
        CraftEngine.CraftResult result = createResult(true, 0.3, 4.0, false);

        double reward = rewardModel.calculate(state, action, result);
        double baseline = rewardModel.calculate(createState(false), action, result);

        // 同样的结果，触发安全审查后奖励必须更低
        assertThat(reward).isLessThan(baseline);
    }

    @Test
    void shouldRewardFastCompletion() {
        State state = createState(false);
        Action action = new Action(Action.ActionType.SELECT_TOOL, "web_search");
        CraftEngine.CraftResult result = createResult(true, 0.2, 4.0, false); // 时间比例低 = 快速完成

        double reward = rewardModel.calculate(state, action, result);

        // 快速完成应有额外奖励
        assertThat(reward).isPositive();
    }

    @Test
    void shouldRewardModifyPlanOnSuccess() {
        State state = createState(false);
        Action action = new Action(Action.ActionType.MODIFY_PLAN, "compress");
        CraftEngine.CraftResult result = createResult(true, 0.5, 4.0, false);

        double reward = rewardModel.calculate(state, action, result);

        // MODIFY_PLAN 且成功应有额外奖励
        assertThat(reward).isPositive();
    }

    @Test
    void shouldReturnDefaultRewardForNullResult() {
        State state = createState(false);
        Action action = new Action(Action.ActionType.CONTINUE);

        double reward = rewardModel.calculate(state, action, null);

        // 空结果默认返回负奖励（视为失败）
        assertThat(reward).isNegative();
    }

    private State createState(boolean safetyTriggered) {
        return State.builder()
                .taskType("RESEARCH_REPORT")
                .currentStepIndex(1)
                .totalSteps(5)
                .tokenUsageRatio(0.3)
                .timeUsageRatio(0.2)
                .historicalSuccessRate(0.6)
                .hasReplanned(false)
                .hasSafetyTriggered(safetyTriggered)
                .avgUserRating(0.0)
                .stepPriority("MEDIUM")
                .build();
    }

    private CraftEngine.CraftResult createResult(boolean success, double timeRatio,
                                                   double userRating, boolean budgetExceeded) {
        CraftEngine.CraftResult result = new CraftEngine.CraftResult();
        result.setOutput("Test output");
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("success", success);
        metadata.put("timeUsageRatio", timeRatio);
        metadata.put("userRating", userRating);
        metadata.put("budgetExceeded", budgetExceeded);
        metadata.put("toolsUsed", 2);
        metadata.put("toolsPlanned", 3);
        metadata.put("reviewerScore", 0.8);
        metadata.put("sourceCoverage", 0.6);
        result.setMetadata(metadata);
        return result;
    }
}
