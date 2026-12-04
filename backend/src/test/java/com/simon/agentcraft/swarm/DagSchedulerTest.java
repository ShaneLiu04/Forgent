package com.simon.agentcraft.swarm;

import com.simon.agentcraft.entity.CraftTask;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DagSchedulerTest {

    @Test
    void shouldScheduleIndependentStepsInOneLayer() {
        CraftTask.Step s1 = step("s1", 1);
        CraftTask.Step s2 = step("s2", 2);
        CraftTask.Step s3 = step("s3", 3);

        List<List<CraftTask.Step>> layers = DagScheduler.scheduleLayers(List.of(s1, s2, s3));

        assertThat(layers).hasSize(1);
        assertThat(layers.get(0)).extracting(CraftTask.Step::getId).containsExactlyInAnyOrder("s1", "s2", "s3");
    }

    @Test
    void shouldScheduleLinearDependenciesInMultipleLayers() {
        CraftTask.Step s1 = step("s1", 1);
        CraftTask.Step s2 = step("s2", 2, "s1");
        CraftTask.Step s3 = step("s3", 3, "s2");

        List<List<CraftTask.Step>> layers = DagScheduler.scheduleLayers(List.of(s1, s2, s3));

        assertThat(layers).hasSize(3);
        assertThat(layers.get(0)).extracting(CraftTask.Step::getId).containsExactly("s1");
        assertThat(layers.get(1)).extracting(CraftTask.Step::getId).containsExactly("s2");
        assertThat(layers.get(2)).extracting(CraftTask.Step::getId).containsExactly("s3");
    }

    @Test
    void shouldScheduleDiamondDependencies() {
        CraftTask.Step s1 = step("s1", 1);
        CraftTask.Step s2 = step("s2", 2, "s1");
        CraftTask.Step s3 = step("s3", 3, "s1");
        CraftTask.Step s4 = step("s4", 4, "s2", "s3");

        List<List<CraftTask.Step>> layers = DagScheduler.scheduleLayers(List.of(s1, s2, s3, s4));

        assertThat(layers).hasSize(3);
        assertThat(layers.get(0)).extracting(CraftTask.Step::getId).containsExactly("s1");
        assertThat(layers.get(1)).extracting(CraftTask.Step::getId).containsExactlyInAnyOrder("s2", "s3");
        assertThat(layers.get(2)).extracting(CraftTask.Step::getId).containsExactly("s4");
    }

    @Test
    void shouldDetectCycle() {
        CraftTask.Step s1 = step("s1", 1, "s3");
        CraftTask.Step s2 = step("s2", 2, "s1");
        CraftTask.Step s3 = step("s3", 3, "s2");

        assertThat(DagScheduler.hasCycle(List.of(s1, s2, s3))).isTrue();
        assertThatThrownBy(() -> DagScheduler.scheduleLayers(List.of(s1, s2, s3)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("循环依赖");
    }

    @Test
    void shouldDetectMissingDependency() {
        CraftTask.Step s1 = step("s1", 1, "nonexistent");

        assertThatThrownBy(() -> DagScheduler.scheduleLayers(List.of(s1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("依赖不存在");
    }

    private CraftTask.Step step(String id, int order, String... dependencies) {
        CraftTask.Step step = new CraftTask.Step();
        step.setId(id);
        step.setName("Step " + id);
        step.setOrder(order);
        step.setDescription("Description of " + id);
        step.setDependencies(dependencies != null ? List.of(dependencies) : List.of());
        return step;
    }
}
