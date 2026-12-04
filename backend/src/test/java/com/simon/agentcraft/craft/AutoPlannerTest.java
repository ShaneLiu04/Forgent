package com.simon.agentcraft.craft;

import com.simon.agentcraft.entity.CraftTask;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AutoPlannerTest {

    private static final String VALID_PLAN = """
            好的，计划如下：
            ```json
            {"steps":[
              {"id":"a","name":"检索资料","description":"多源检索","tools":["web_search","rm_rf"],"dependsOn":[]},
              {"id":"b","name":"收集数据","description":"统计数据","tools":["data_query"],"dependsOn":[]},
              {"id":"c","name":"撰写","description":"成文","dependsOn":["a","b"],"checkpoint":true,"priority":"high"}
            ]}
            ```
            """;

    @Test
    void parsesValidLlmPlanIntoParallelDag() {
        List<CraftTask.Step> steps = AutoPlanner.parseLlmPlan(VALID_PLAN).orElseThrow();

        assertThat(steps).hasSize(3);
        CraftTask.Step write = steps.get(2);
        assertThat(write.getName()).isEqualTo("撰写");
        assertThat(write.getOrder()).isEqualTo(2);
        assertThat(write.getDependencies()).containsExactlyInAnyOrder(steps.get(0).getId(), steps.get(1).getId());
        assertThat(write.isCheckpoint()).isTrue();
        assertThat(write.getPriority()).isEqualTo(CraftTask.Step.Priority.HIGH);
        // 两个检索步骤同层并行，且非白名单工具被丢弃
        assertThat(steps.get(0).getOrder()).isEqualTo(1);
        assertThat(steps.get(1).getOrder()).isEqualTo(1);
        assertThat(steps.get(0).getTools()).containsExactly("web_search");
    }

    @Test
    void rejectsCyclicPlan() {
        String cyclic = """
                {"steps":[{"id":"a","name":"A","dependsOn":["b"]},{"id":"b","name":"B","dependsOn":["a"]}]}
                """;
        assertThat(AutoPlanner.parseLlmPlan(cyclic)).isEmpty();
    }

    @Test
    void rejectsUnknownDependencyDuplicateIdsAndBadSizes() {
        assertThat(AutoPlanner.parseLlmPlan(
                "{\"steps\":[{\"id\":\"a\",\"name\":\"A\"},{\"id\":\"b\",\"name\":\"B\",\"dependsOn\":[\"x\"]}]}")).isEmpty();
        assertThat(AutoPlanner.parseLlmPlan(
                "{\"steps\":[{\"id\":\"a\",\"name\":\"A\"},{\"id\":\"a\",\"name\":\"B\"}]}")).isEmpty();
        assertThat(AutoPlanner.parseLlmPlan("{\"steps\":[{\"id\":\"a\",\"name\":\"A\"}]}")).isEmpty();
        assertThat(AutoPlanner.parseLlmPlan("当前 LLM 服务繁忙，请稍后重试。")).isEqualTo(Optional.empty());
    }

    @Test
    void fallsBackToTemplateWithParallelStagesWhenLlmFails() {
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.call(anyString())).thenReturn("not json");
        AutoPlanner planner = new AutoPlanner(chatModel);

        CraftTask plan = planner.plan("写一份新能源汽车行业研究报告", Map.of("tokens", 9000, "timeMs", 90000));

        assertThat(plan.getEstimatedBudget()).containsEntry("planSource", "template");
        Map<Integer, List<String>> stages = plan.getSteps().stream().collect(
                Collectors.groupingBy(CraftTask.Step::getOrder, Collectors.mapping(CraftTask.Step::getName, Collectors.toList())));
        assertThat(stages.get(2)).containsExactlyInAnyOrder("信息检索", "数据收集");
        CraftTask.Step analysis = plan.getSteps().stream().filter(s -> s.getName().equals("分析整理")).findFirst().orElseThrow();
        Set<String> stage2Ids = plan.getSteps().stream().filter(s -> s.getOrder() == 2)
                .map(CraftTask.Step::getId).collect(Collectors.toSet());
        assertThat(analysis.getDependencies()).containsExactlyInAnyOrderElementsOf(stage2Ids);
    }

    @Test
    void usesValidatedLlmPlanAndCarriesReplanFeedbackIntoPrompt() {
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.call(anyString())).thenAnswer(inv -> {
            String prompt = inv.getArgument(0);
            assertThat(prompt).contains("缺少数据来源");
            return VALID_PLAN;
        });
        AutoPlanner planner = new AutoPlanner(chatModel);

        CraftTask plan = planner.replan("调研 AI Agent 框架", Map.of(), "缺少数据来源");

        assertThat(plan.getEstimatedBudget()).containsEntry("planSource", "llm");
        assertThat(plan.getSteps()).hasSize(3);
    }
}
