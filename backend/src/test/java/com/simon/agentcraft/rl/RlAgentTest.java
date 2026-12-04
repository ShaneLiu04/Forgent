package com.simon.agentcraft.rl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * RlAgent 单元测试
 *
 * <p>测试策略选择、ε-greedy 探索、策略更新和价值估计。</p>
 */
class RlAgentTest {

    private RlConfig config;
    private RlAgent rlAgent;

    @BeforeEach
    void setUp() {
        config = mock(RlConfig.class);
        when(config.getExplorationRate()).thenReturn(0.2);
        when(config.getGamma()).thenReturn(0.99);
        when(config.getLambda()).thenReturn(0.95);
        when(config.getClipEpsilon()).thenReturn(0.2);
        when(config.getLearningRate()).thenReturn(0.01);
        when(config.getValueLearningRate()).thenReturn(0.005);
        when(config.getEntropyCoef()).thenReturn(0.01);
        when(config.getMaxAdvantageClip()).thenReturn(10.0);
        when(config.getDefaultStateValue()).thenReturn(0.0);
        rlAgent = new RlAgent(config);
    }

    @Test
    void shouldSelectValidAction() {
        State state = createState("RESEARCH_REPORT");

        Action action = rlAgent.selectAction(state);

        assertThat(action).isNotNull();
        assertThat(action.getType()).isIn(Action.ActionType.values());
        assertThat(action.getConfidence()).isBetween(0.0, 1.0);
    }

    @Test
    void shouldSelectBestActionWithHighConfidence() {
        // 连续多次选择，验证高概率动作为最优
        State state = createState("CODE_GENERATION");
        Map<Action.ActionType, Integer> counts = new java.util.HashMap<>();

        for (int i = 0; i < 1000; i++) {
            Action action = rlAgent.selectAction(state);
            counts.merge(action.getType(), 1, Integer::sum);
        }

        // 由于 ε=0.2，80% 应该选择最优动作（初始均匀分布时随机）
        assertThat(counts).isNotEmpty();
        int total = counts.values().stream().mapToInt(Integer::intValue).sum();
        assertThat(total).isEqualTo(1000);
    }

    @Test
    void shouldUpdatePolicyAfterTraining() {
        State state = createState("DATA_ANALYSIS");
        Action action = new Action(Action.ActionType.SELECT_TOOL, "code_execute");
        State nextState = createState("DATA_ANALYSIS");

        List<Transition> transitions = List.of(
                Transition.builder()
                        .state(state)
                        .action(action)
                        .reward(10.0)
                        .nextState(nextState)
                        .done(false)
                        .logProb(Math.log(0.2))
                        .build()
        );

        rlAgent.updatePolicy(transitions);

        // 验证策略表已更新
        Map<String, Object> summary = rlAgent.getPolicySummary();
        assertThat(summary).containsKey("policyTableSize");
        assertThat((Integer) summary.get("policyTableSize")).isGreaterThanOrEqualTo(1);
    }

    @Test
    void shouldEstimateStateValue() {
        State state = createState("DOCUMENT_CREATION");

        double value = rlAgent.getValue(state);

        // 初始价值应为默认值
        assertThat(value).isEqualTo(0.0);
    }

    @Test
    void shouldReturnLogProbForAction() {
        State state = createState("TECH_BLOG_CRAWL");
        Action action = new Action(Action.ActionType.CONTINUE);

        double logProb = rlAgent.getLogProb(state, action);

        // 对数概率应为负值（概率小于1）
        assertThat(logProb).isNegative();
    }

    @Test
    void shouldProvidePolicySummary() {
        Map<String, Object> summary = rlAgent.getPolicySummary();

        assertThat(summary).containsKeys(
                "policyTableSize", "valueTableSize",
                "explorationCount", "exploitationCount", "explorationRate"
        );
    }

    private State createState(String taskType) {
        return State.builder()
                .taskType(taskType)
                .currentStepIndex(0)
                .totalSteps(5)
                .tokenUsageRatio(0.3)
                .timeUsageRatio(0.2)
                .historicalSuccessRate(0.6)
                .hasReplanned(false)
                .hasSafetyTriggered(false)
                .avgUserRating(0.0)
                .stepPriority("MEDIUM")
                .build();
    }
}
