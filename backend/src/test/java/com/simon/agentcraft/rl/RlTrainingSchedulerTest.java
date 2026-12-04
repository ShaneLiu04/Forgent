package com.simon.agentcraft.rl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * RlTrainingScheduler 单元测试
 *
 * <p>测试训练调度、样本检查、手动训练和状态查询。</p>
 */
class RlTrainingSchedulerTest {

    private RlAgent rlAgent;
    private PpoTrainer ppoTrainer;
    private RlConfig config;
    private RlTrainingScheduler scheduler;

    @BeforeEach
    void setUp() {
        rlAgent = mock(RlAgent.class);
        ppoTrainer = mock(PpoTrainer.class);
        config = mock(RlConfig.class);
        when(config.getMinSamplesForTraining()).thenReturn(50);
        when(config.getTrainingCron()).thenReturn("0 0 2 * * ?");
        when(config.getBatchSize()).thenReturn(32);
        when(config.getMaxPolicyTableSize()).thenReturn(10000);
        when(config.getCheckpointPath()).thenReturn("./rl-checkpoints");
        when(config.getEpochs()).thenReturn(4);
        when(config.getGamma()).thenReturn(0.99);
        when(config.getLambda()).thenReturn(0.95);

        scheduler = new RlTrainingScheduler(rlAgent, ppoTrainer, config);
    }

    @Test
    void shouldSkipTrainingWhenInsufficientSamples() {
        when(ppoTrainer.getBufferSize()).thenReturn(10);

        boolean triggered = scheduler.tryTraining("test");

        assertThat(triggered).isFalse();
    }

    @Test
    void shouldTriggerTrainingWhenEnoughSamples() {
        when(ppoTrainer.getBufferSize()).thenReturn(100);
        when(ppoTrainer.train(any())).thenReturn(Map.of("round", 1));

        boolean triggered = scheduler.tryTraining("test");

        // 由于提交到线程池，直接返回 true
        assertThat(triggered).isTrue();
    }

    @Test
    void shouldReturnTrainingStatus() {
        when(ppoTrainer.getBufferSize()).thenReturn(60);
        when(rlAgent.getPolicySummary()).thenReturn(Map.of("policyTableSize", 10));
        when(ppoTrainer.getLastMetrics()).thenReturn(Map.of("round", 1));

        Map<String, Object> status = scheduler.getTrainingStatus();

        assertThat(status).containsKeys("enabled", "bufferSize", "isTraining", "policySummary", "lastMetrics");
        assertThat(status.get("enabled")).isEqualTo(true);
    }

    @Test
    void shouldReturnManualTrainingResult() {
        when(ppoTrainer.getBufferSize()).thenReturn(60);
        when(ppoTrainer.train(any())).thenReturn(Map.of("round", 1));

        Map<String, Object> result = scheduler.manualTraining();

        assertThat(result).containsKeys("triggered", "bufferSize", "lastTrainingSampleCount", "lastTrainingTimeMs");
    }

    @Test
    void shouldPreventConcurrentTraining() {
        when(ppoTrainer.getBufferSize()).thenReturn(100);

        boolean first = scheduler.tryTraining("test");
        assertThat(first).isTrue();

        // 第二次尝试应失败（锁未释放）
        boolean second = scheduler.tryTraining("test");
        assertThat(second).isFalse();
    }

    @Test
    void shouldInitWithoutErrors() {
        // 验证 PostConstruct 初始化不抛出异常
        scheduler.init();
    }
}
