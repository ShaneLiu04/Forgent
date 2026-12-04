package com.simon.agentcraft.abtest;

import com.simon.agentcraft.abtest.entity.AbExperiment;
import com.simon.agentcraft.abtest.entity.AbExperimentVariant;
import com.simon.agentcraft.abtest.mapper.AbExperimentMapper;
import com.simon.agentcraft.abtest.mapper.AbExperimentVariantMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * A/B 实验分流路由器单元测试
 *
 * <p>验证稳定哈希分配的核心性质：同一 userId 在同一实验下始终命中同一 variant。</p>
 */
@ExtendWith(MockitoExtension.class)
class ExperimentRouterTest {

    @Mock
    private AbExperimentMapper experimentMapper;

    @Mock
    private AbExperimentVariantMapper variantMapper;

    private ExperimentRouter router;

    @BeforeEach
    void setUp() {
        router = new ExperimentRouter(experimentMapper, variantMapper);
    }

    @Test
    void shouldReturnNullWhenNoRunningExperiment() {
        when(experimentMapper.selectRunningByType("model")).thenReturn(List.of());
        assertThat(router.assign("user-1", "model")).isNull();
    }

    @Test
    void shouldReturnNullWhenTrafficPercentIsZero() {
        AbExperiment experiment = runningExperiment("model", 0);
        when(experimentMapper.selectRunningByType("model")).thenReturn(List.of(experiment));
        when(variantMapper.selectActiveByExperimentId(experiment.getId()))
                .thenReturn(List.of(activeVariant("A", 100)));

        assertThat(router.assign("user-1", "model")).isNull();
    }

    @Test
    void shouldAssignSameVariantForSameUser() {
        AbExperiment experiment = runningExperiment("model", 100);
        when(experimentMapper.selectRunningByType("model")).thenReturn(List.of(experiment));
        when(variantMapper.selectActiveByExperimentId(experiment.getId()))
                .thenReturn(List.of(
                        activeVariant("control", 50),
                        activeVariant("treatment", 50)
                ));

        AbExperimentVariant first = router.assign("user-stable", "model");
        assertThat(first).isNotNull();

        for (int i = 0; i < 20; i++) {
            AbExperimentVariant repeated = router.assign("user-stable", "model");
            assertThat(repeated.getId()).isEqualTo(first.getId());
        }
    }

    @Test
    void shouldDistributeApproximatelyByWeight() {
        AbExperiment experiment = runningExperiment("model", 100);
        when(experimentMapper.selectRunningByType("model")).thenReturn(List.of(experiment));
        when(variantMapper.selectActiveByExperimentId(experiment.getId()))
                .thenReturn(List.of(
                        activeVariant("control", 70),
                        activeVariant("treatment", 30)
                ));

        int controlCount = 0;
        int treatmentCount = 0;
        int total = 1000;
        for (int i = 0; i < total; i++) {
            AbExperimentVariant variant = router.assign("user-" + i, "model");
            if ("control".equals(variant.getName())) {
                controlCount++;
            } else {
                treatmentCount++;
            }
        }

        // 70/30 分配，允许 ±10% 误差
        assertThat(controlCount).isBetween((int) (total * 0.6), (int) (total * 0.8));
        assertThat(treatmentCount).isBetween((int) (total * 0.2), (int) (total * 0.4));
    }

    @Test
    void shouldSkipExperimentOutsideTimeWindow() {
        AbExperiment experiment = runningExperiment("model", 100);
        experiment.setEndTime(LocalDateTime.now().minusDays(1));
        when(experimentMapper.selectRunningByType("model")).thenReturn(List.of(experiment));

        assertThat(router.assign("user-1", "model")).isNull();
    }

    @Test
    void shouldReturnNullWhenNoActiveVariant() {
        AbExperiment experiment = runningExperiment("model", 100);
        when(experimentMapper.selectRunningByType("model")).thenReturn(List.of(experiment));
        // 数据库层已过滤 disabled，mapper 返回空列表
        when(variantMapper.selectActiveByExperimentId(experiment.getId()))
                .thenReturn(List.of());

        assertThat(router.assign("user-1", "model")).isNull();
    }

    private AbExperiment runningExperiment(String type, int trafficPercent) {
        AbExperiment experiment = new AbExperiment();
        experiment.setId(1L);
        experiment.setName("test-experiment");
        experiment.setType(type);
        experiment.setStatus("running");
        experiment.setTrafficPercent(trafficPercent);
        experiment.setStartTime(LocalDateTime.now().minusDays(1));
        experiment.setEndTime(LocalDateTime.now().plusDays(1));
        return experiment;
    }

    private AbExperimentVariant activeVariant(String name, int weight) {
        AbExperimentVariant variant = new AbExperimentVariant();
        variant.setId((long) (name.hashCode() & 0x7FFFFFFF));
        variant.setExperimentId(1L);
        variant.setName(name);
        variant.setWeight(weight);
        variant.setStatus("active");
        return variant;
    }
}
