package com.simon.agentcraft.loop.budget;

import com.simon.agentcraft.harness.api.HarnessAction;
import com.simon.agentcraft.harness.api.HarnessContext;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.harness.budget.BudgetTracker;
import com.simon.agentcraft.loop.api.Loop;
import com.simon.agentcraft.loop.api.LoopContext;
import com.simon.agentcraft.loop.api.LoopOutcome;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 预算监控 Loop
 *
 * <p>在每次循环结束后检查整体预算，预算耗尽时强制终止循环，避免无限迭代。</p>
 */
@Slf4j
@Component
@Order(5)
@RequiredArgsConstructor
public class BudgetLoop implements Loop {

    private final BudgetTracker budgetTracker;

    @Override
    public String name() {
        return "budget";
    }

    @Override
    public LoopOutcome evaluate(LoopContext context) {
        HarnessDecision decision = budgetTracker.checkCraftBudget(
                context.getCraftId(), context.getBudgetTotal(), context.getBudgetUsed());

        return switch (decision.getAction()) {
            case BLOCK -> LoopOutcome.abort("预算已耗尽: " + decision.getReason());
            case WARN -> LoopOutcome.continueLoop("预算告警: " + decision.getReason());
            default -> LoopOutcome.continueLoop("预算充足");
        };
    }
}
