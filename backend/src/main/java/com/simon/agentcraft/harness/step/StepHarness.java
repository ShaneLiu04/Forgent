package com.simon.agentcraft.harness.step;

import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.harness.api.Harness;
import com.simon.agentcraft.harness.api.HarnessAction;
import com.simon.agentcraft.harness.api.HarnessContext;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.harness.api.HarnessLevel;
import com.simon.agentcraft.harness.budget.BudgetTracker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 步骤级安全与预算 Harness
 *
 * <p>在每个 Swarm 步骤执行前后调用，检查步骤预算、输出长度、风险等级。</p>
 */
@Slf4j
@Component
@Order(40)
@RequiredArgsConstructor
public class StepHarness implements Harness {

    private final BudgetTracker budgetTracker;

    @Override
    public String name() {
        return "step-safety";
    }

    @Override
    public boolean supports(HarnessLevel level) {
        return level == HarnessLevel.PER_STEP;
    }

    @Override
    public HarnessDecision evaluate(HarnessContext context) {
        CraftTask.Step step = context.getCurrentStep();
        if (step == null) {
            return HarnessDecision.allow("无步骤信息");
        }

        // 检查步骤预算是否已耗尽
        HarnessDecision budgetDecision = budgetTracker.checkStepBudget(context);
        if (budgetDecision.getAction() != HarnessAction.ALLOW) {
            return budgetDecision;
        }

        // 检查步骤输出是否为空（执行后）
        String output = step.getOutput();
        if (output != null && output.isBlank()) {
            log.warn("[StepHarness] 步骤 {} 输出为空", step.getName());
            return HarnessDecision.warn("步骤输出为空", "step-empty-output");
        }

        return HarnessDecision.allow("步骤检查通过");
    }
}
