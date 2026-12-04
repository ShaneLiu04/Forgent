package com.simon.agentcraft.rl;

import com.simon.agentcraft.craft.CraftEngine;
import com.simon.agentcraft.entity.CraftTask;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * RlEnvironment 单元测试
 *
 * <p>测试状态生成、动作应用、奖励计算和环境终止。</p>
 */
class RlEnvironmentTest {

    private RewardModel rewardModel;
    private RlEnvironment rlEnvironment;

    @BeforeEach
    void setUp() {
        rewardModel = mock(RewardModel.class);
        rlEnvironment = new RlEnvironment(rewardModel);
    }

    @Test
    void shouldGenerateStateForTask() {
        CraftTask task = createTask();

        State state = rlEnvironment.getCurrentState("test-craft-000", task);

        assertThat(state).isNotNull();
        assertThat(state.getTaskType()).isEqualTo("RESEARCH_REPORT");
        assertThat(state.toSignature()).isNotBlank();
    }

    @Test
    void shouldReturnDefaultStateForNullTask() {
        State state = rlEnvironment.getCurrentState("test-craft-000", null);

        assertThat(state).isNotNull();
        assertThat(state.getTaskType()).isEqualTo("UNKNOWN");
    }

    @Test
    void shouldApplyActionAndReturnNextState() {
        CraftTask task = createTask();
        String craftId = "test-craft-001";
        Action action = new Action(Action.ActionType.SELECT_TOOL, "web_search");

        RlEnvironment.StepResult result = rlEnvironment.applyAction(craftId, action, task);

        assertThat(result).isNotNull();
        assertThat(result.nextState()).isNotNull();
        assertThat(result.done()).isFalse();
    }

    @Test
    void shouldCalculateRewardForSuccess() {
        CraftEngine.CraftResult result = new CraftEngine.CraftResult();
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("success", true);
        metadata.put("timeUsageRatio", 0.5);
        metadata.put("userRating", 4.5);
        metadata.put("budgetExceeded", false);
        metadata.put("toolsUsed", 2);
        metadata.put("toolsPlanned", 3);
        result.setMetadata(metadata);

        double reward = rlEnvironment.calculateReward(result);

        // 成功 + 好评 + 更少工具 + 时间效率 → 奖励应 > 10
        assertThat(reward).isGreaterThan(10.0);
    }

    @Test
    void shouldCalculateNegativeRewardForFailure() {
        CraftEngine.CraftResult result = new CraftEngine.CraftResult();
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("success", false);
        metadata.put("timeUsageRatio", 1.2);
        metadata.put("userRating", 1.5);
        metadata.put("budgetExceeded", true);
        result.setMetadata(metadata);

        double reward = rlEnvironment.calculateReward(result);

        // 失败 + 差评 + 预算超限 → 应为负值
        assertThat(reward).isNegative();
    }

    @Test
    void shouldTerminateEpisodeAndCleanState() {
        String craftId = "test-craft-002";
        CraftTask task = createTask();
        Action action = new Action(Action.ActionType.SELECT_TOOL, "web_search");

        // 先应用动作
        rlEnvironment.applyAction(craftId, action, task);

        // 终止 episode
        rlEnvironment.terminateEpisode(craftId);

        // 再次获取状态应不受影响（环境状态已清理，但新状态会生成）
        State state = rlEnvironment.getCurrentState("test-craft-000", task);
        assertThat(state).isNotNull();
    }

    @Test
    void shouldRecordSafetyTrigger() {
        String craftId = "test-craft-003";
        CraftTask task = createTask();

        rlEnvironment.recordSafetyTrigger(craftId);
        State state = rlEnvironment.getCurrentState(craftId, task);

        assertThat(state.isHasSafetyTriggered()).isTrue();
    }

    @Test
    void shouldRecordReplan() {
        String craftId = "test-craft-004";
        CraftTask task = createTask();

        rlEnvironment.recordReplan(craftId);
        State state = rlEnvironment.getCurrentState(craftId, task);

        assertThat(state.isHasReplanned()).isTrue();
    }

    @Test
    void shouldReturnDefaultRewardForNullResult() {
        double reward = rlEnvironment.calculateReward(null);

        assertThat(reward).isEqualTo(-5.0);
    }

    private CraftTask createTask() {
        CraftTask task = new CraftTask();
        task.setGoal("测试研究任务");
        task.setTaskType(CraftTask.TaskType.RESEARCH_REPORT);

        List<CraftTask.Step> steps = new ArrayList<>();
        CraftTask.Step step1 = new CraftTask.Step();
        step1.setId("step-1");
        step1.setName("信息检索");
        step1.setOrder(1);
        step1.setTools(List.of("web_search", "knowledge_base"));
        step1.setPriority(CraftTask.Step.Priority.HIGH);
        steps.add(step1);

        CraftTask.Step step2 = new CraftTask.Step();
        step2.setId("step-2");
        step2.setName("内容撰写");
        step2.setOrder(2);
        step2.setTools(List.of());
        step2.setPriority(CraftTask.Step.Priority.MEDIUM);
        steps.add(step2);

        task.setSteps(steps);

        Map<String, Object> estimatedBudget = new HashMap<>();
        estimatedBudget.put("estimatedTokens", 5000);
        estimatedBudget.put("estimatedTimeMs", 60000);
        task.setEstimatedBudget(estimatedBudget);

        Map<String, Object> actualBudget = new HashMap<>();
        actualBudget.put("actualTokens", 2000);
        actualBudget.put("actualTimeMs", 30000);
        task.setActualBudget(actualBudget);

        return task;
    }
}
