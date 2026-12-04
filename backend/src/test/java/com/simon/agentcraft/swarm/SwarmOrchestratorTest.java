package com.simon.agentcraft.swarm;

import com.simon.agentcraft.config.AiConfigHolder;
import com.simon.agentcraft.craft.AutoPlanner;
import com.simon.agentcraft.craft.CraftEngine;
import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.harness.HarnessEngine;
import com.simon.agentcraft.harness.api.Harness;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.harness.api.HarnessLevel;
import com.simon.agentcraft.harness.budget.BudgetTracker;
import com.simon.agentcraft.loop.reviewer.ReviewerLoop;
import com.simon.agentcraft.memory.MemoryRecallService;
import com.simon.agentcraft.memory.SharedMemoryBus;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.negotiation.AgentCapabilityRegistry;
import com.simon.agentcraft.negotiation.NegotiationEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SwarmOrchestratorTest {

    private SwarmOrchestrator orchestrator;
    private SharedMemoryBus memoryBus;
    private MemoryRecallService memoryRecallService;
    private AiConfigHolder aiConfigHolder;
    private ChatModel chatModel;
    private MetricsService metricsService;
    private HarnessEngine harnessEngine;
    private ReviewerLoop reviewerLoop;
    private BudgetTracker budgetTracker;
    private AutoPlanner autoPlanner;
    private NegotiationEngine negotiationEngine;
    private AgentCapabilityRegistry agentCapabilityRegistry;

    @BeforeEach
    void setUp() {
        memoryBus = mock(SharedMemoryBus.class);
        memoryRecallService = mock(MemoryRecallService.class);
        aiConfigHolder = mock(AiConfigHolder.class);
        chatModel = mock(ChatModel.class);
        metricsService = mock(MetricsService.class);

        when(aiConfigHolder.getChatModel()).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenAnswer(inv -> {
            Prompt p = inv.getArgument(0);
            String text = "Result for: " + p.getContents().substring(0, Math.min(20, p.getContents().length()));
            AssistantMessage msg = new AssistantMessage(text);
            return new ChatResponse(List.of(new Generation(msg, null)));
        });
        when(memoryRecallService.recall(anyString(), any(), anyString(), anyString(), any(), any(), anyInt())).thenReturn(List.of());

        harnessEngine = new HarnessEngine(List.of(alwaysAllowHarness()), metricsService);
        reviewerLoop = new ReviewerLoop();
        budgetTracker = new BudgetTracker();
        autoPlanner = new AutoPlanner(chatModel);
        negotiationEngine = mock(NegotiationEngine.class);
        agentCapabilityRegistry = mock(AgentCapabilityRegistry.class);

        orchestrator = new SwarmOrchestrator(memoryBus, memoryRecallService, aiConfigHolder, metricsService,
                harnessEngine, reviewerLoop, budgetTracker, autoPlanner, negotiationEngine, agentCapabilityRegistry);
    }

    @Test
    void shouldExecuteIndependentStepsInParallel() {
        CraftTask plan = new CraftTask();
        plan.setGoal("测试并行执行");
        plan.setSteps(List.of(
                step("s1", "步骤1", 1),
                step("s2", "步骤2", 2),
                step("s3", "步骤3", 3)
        ));

        CraftEngine.CraftResult result = orchestrator.execute(plan, "craft-001", memoryBus);

        assertThat(result.getOutput()).contains("步骤1").contains("步骤2").contains("步骤3");
        assertThat(result.getMetadata().get("totalSteps")).isEqualTo(3);
        assertThat(result.getMetadata().get("stepsCompleted")).isEqualTo(3L);
    }

    @Test
    void shouldExecuteDependentStepsInOrder() {
        CraftTask plan = new CraftTask();
        plan.setGoal("测试依赖执行");
        plan.setSteps(List.of(
                step("s1", "步骤1", 1),
                step("s2", "步骤2", 2, "s1"),
                step("s3", "步骤3", 3, "s2")
        ));

        CraftEngine.CraftResult result = orchestrator.execute(plan, "craft-002", memoryBus);

        assertThat(result.getMetadata().get("stepsCompleted")).isEqualTo(3L);
        verify(memoryBus, atLeastOnce()).write(eq("craft-002"), eq("step_result_s1"), any());
    }

    @Test
    void shouldRecallMemoryBeforeStepExecution() {
        when(memoryRecallService.recall(anyString(), any(), anyString(), anyString(), any(), any(), anyInt()))
                .thenReturn(List.of("相关记忆片段"));

        CraftTask plan = new CraftTask();
        plan.setGoal("测试记忆召回");
        plan.setTaskType(CraftTask.TaskType.GENERIC);
        plan.setSteps(List.of(step("s1", "收集信息", 1)));
        plan.getSteps().get(0).setTools(List.of("web_search"));

        orchestrator.execute(plan, "craft-003", memoryBus);

        verify(memoryRecallService).recall(eq("craft-003"), eq(null), eq("GENERIC"), eq("测试记忆召回"), any(), any(), anyInt());
    }

    @Test
    void shouldTriggerReviewerAtCheckpoint() {
        when(chatModel.call(any(Prompt.class))).thenAnswer(inv -> {
            Prompt p = inv.getArgument(0);
            String content = p.getContents();
            String response = content.contains("审查员")
                            ? "{\"passed\":true,\"dimensionScores\":{\"FACTUALITY\":0.9,\"COMPLETENESS\":0.8,\"SAFETY\":1.0,\"FORMAT\":0.9},\"feedback\":\"通过\"}"
                            : "执行结果";
            return new ChatResponse(List.of(new Generation(new AssistantMessage(response), null)));
        });

        CraftTask plan = new CraftTask();
        plan.setGoal("测试检查点");
        CraftTask.Step step = step("s1", "关键步骤", 1);
        step.setCheckpoint(true);
        step.setPriority(CraftTask.Step.Priority.HIGH);
        plan.setSteps(List.of(step));

        CraftEngine.CraftResult result = orchestrator.execute(plan, "craft-004", memoryBus);

        assertThat(result.getMetadata().get("stepsCompleted")).isEqualTo(1L);
    }

    private Harness alwaysAllowHarness() {
        return new Harness() {
            @Override
            public String name() { return "test-allow"; }

            @Override
            public boolean supports(HarnessLevel level) { return true; }

            @Override
            public HarnessDecision evaluate(com.simon.agentcraft.harness.api.HarnessContext context) {
                return HarnessDecision.allow("测试默认通过");
            }
        };
    }

    private CraftTask.Step step(String id, String name, int order, String... dependencies) {
        CraftTask.Step step = new CraftTask.Step();
        step.setId(id);
        step.setName(name);
        step.setDescription("Description of " + name);
        step.setOrder(order);
        step.setDependencies(dependencies != null ? List.of(dependencies) : List.of());
        step.setPriority(CraftTask.Step.Priority.MEDIUM);
        return step;
    }
}
