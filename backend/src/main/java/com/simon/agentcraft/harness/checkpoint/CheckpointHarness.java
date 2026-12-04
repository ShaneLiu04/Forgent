package com.simon.agentcraft.harness.checkpoint;

import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.harness.api.Harness;
import com.simon.agentcraft.harness.api.HarnessContext;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.harness.api.HarnessLevel;
import com.simon.agentcraft.reflection.CheckpointService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * 检查点质量 Harness
 *
 * <p>激活现有 CheckpointService，在 Swarm 执行的关键步骤进行质量/预算/风险评估。</p>
 */
@Slf4j
@Component
@Order(30)
@RequiredArgsConstructor
public class CheckpointHarness implements Harness {

    private final CheckpointService checkpointService;

    @Override
    public String name() {
        return "checkpoint";
    }

    @Override
    public boolean supports(HarnessLevel level) {
        return level == HarnessLevel.PER_STEP;
    }

    @Override
    public HarnessDecision evaluate(HarnessContext context) {
        CraftTask plan = context.getPlan();
        CraftTask.Step step = context.getCurrentStep();
        if (plan == null || step == null) {
            return HarnessDecision.allow("无计划或步骤信息");
        }

        // 仅在 checkpoint 步骤触发
        if (!step.isCheckpoint()) {
            return HarnessDecision.allow("非检查点步骤");
        }

        String stepOutput = step.getOutput() != null ? step.getOutput() : "";
        Map<String, Object> budgetUsed = context.getBudgetUsed() != null ? context.getBudgetUsed() : new HashMap<>();
        Map<String, Object> budgetTotal = context.getBudgetTotal() != null ? context.getBudgetTotal() : new HashMap<>();

        CheckpointService.CheckResult result = checkpointService.evaluate(
                step.getId(), stepOutput, plan, budgetUsed, budgetTotal);

        log.info("[CheckpointHarness] 步骤 {} 决策: {}", step.getName(), result.getDecision());

        return switch (result.getDecision()) {
            case PASS -> HarnessDecision.allow("检查点通过: " + result.getReason());
            case FAIL -> HarnessDecision.warn("检查点未通过: " + result.getReason(), "checkpoint-fail");
            case HUMAN -> HarnessDecision.human("检查点需要人工确认: " + result.getReason());
        };
    }
}
