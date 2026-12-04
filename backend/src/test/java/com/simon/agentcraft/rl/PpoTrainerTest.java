package com.simon.agentcraft.rl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * PpoTrainer 单元测试
 *
 * <p>测试训练循环、checkpoint 保存/加载、经验缓冲区管理。</p>
 */
class PpoTrainerTest {

    private RlAgent rlAgent;
    private RlConfig config;
    private PpoTrainer ppoTrainer;

    @BeforeEach
    void setUp() {
        rlAgent = mock(RlAgent.class);
        config = mock(RlConfig.class);
        when(config.getBatchSize()).thenReturn(32);
        when(config.getEpochs()).thenReturn(4);
        when(config.getMaxPolicyTableSize()).thenReturn(10000);
        when(config.getCheckpointPath()).thenReturn("./rl-checkpoints");
        when(config.getGamma()).thenReturn(0.99);
        when(config.getLambda()).thenReturn(0.95);

        ppoTrainer = new PpoTrainer(rlAgent, config);
    }

    @Test
    void shouldSkipTrainingWhenEmptyTrajectories() {
        Map<String, Object> metrics = ppoTrainer.train(List.of());

        assertThat(metrics).containsEntry("skipped", true);
    }

    @Test
    void shouldTrainWithValidTransitions() {
        List<Transition> trajectories = createSampleTransitions(10);

        Map<String, Object> metrics = ppoTrainer.train(trajectories);

        assertThat(metrics).containsKey("round");
        assertThat(metrics).containsKey("avgLoss");
        assertThat(metrics).containsKey("policyTableSize");
    }

    @Test
    void shouldAddExperienceToBuffer() {
        Transition transition = createTransition(0);

        ppoTrainer.addExperience(transition);

        assertThat(ppoTrainer.getBufferSize()).isEqualTo(1);
    }

    @Test
    void shouldSaveAndLoadCheckpoint(@TempDir Path tempDir) {
        String checkpointPath = tempDir.resolve("test_checkpoint.json").toString();
        when(config.getCheckpointPath()).thenReturn(tempDir.toString());

        // 添加一些经验
        for (int i = 0; i < 5; i++) {
            ppoTrainer.addExperience(createTransition(i));
        }

        // 训练一次
        ppoTrainer.train(List.of(createTransition(0)));

        // 保存
        ppoTrainer.saveCheckpoint(checkpointPath);

        // 加载
        ppoTrainer.loadCheckpoint(checkpointPath);

        // 验证：加载不应抛出异常
        assertThat(ppoTrainer.getLastMetrics()).isNotEmpty();
    }

    @Test
    void shouldTrimBufferWhenExceedingLimit() {
        when(config.getBatchSize()).thenReturn(1);
        when(config.getMaxPolicyTableSize()).thenReturn(10);

        PpoTrainer smallTrainer = new PpoTrainer(rlAgent, config);

        // 添加大量经验
        for (int i = 0; i < 50; i++) {
            smallTrainer.addExperience(createTransition(i));
        }

        // 缓冲区大小应受到控制
        assertThat(smallTrainer.getBufferSize()).isLessThanOrEqualTo(30); // maxPolicyTableSize * 2 / 某个因子
    }

    @Test
    void shouldReturnEmptyMetricsBeforeTraining() {
        Map<String, Object> metrics = ppoTrainer.getLastMetrics();

        assertThat(metrics).isEmpty();
    }

    private List<Transition> createSampleTransitions(int count) {
        return java.util.stream.IntStream.range(0, count)
                .mapToObj(this::createTransition)
                .toList();
    }

    private Transition createTransition(int idx) {
        State state = State.builder()
                .taskType("RESEARCH_REPORT")
                .currentStepIndex(idx)
                .totalSteps(5)
                .tokenUsageRatio(0.3)
                .timeUsageRatio(0.2)
                .historicalSuccessRate(0.6)
                .build();
        Action action = new Action(Action.ActionType.SELECT_TOOL, "web_search");
        State nextState = State.builder()
                .taskType("RESEARCH_REPORT")
                .currentStepIndex(idx + 1)
                .totalSteps(5)
                .tokenUsageRatio(0.4)
                .timeUsageRatio(0.3)
                .historicalSuccessRate(0.6)
                .build();

        return Transition.builder()
                .state(state)
                .action(action)
                .reward(5.0)
                .nextState(nextState)
                .done(idx == 4)
                .logProb(Math.log(0.2))
                .build();
    }
}
