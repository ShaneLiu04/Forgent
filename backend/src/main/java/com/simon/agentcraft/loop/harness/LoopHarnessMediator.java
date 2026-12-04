package com.simon.agentcraft.loop.harness;

import com.simon.agentcraft.harness.api.HarnessAction;
import com.simon.agentcraft.harness.api.HarnessContext;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.harness.api.HarnessLevel;
import com.simon.agentcraft.harness.HarnessEngine;
import com.simon.agentcraft.loop.api.LoopContext;
import com.simon.agentcraft.loop.api.LoopOutcome;
import com.simon.agentcraft.loop.api.LoopStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Loop 与 Harness 协调器
 *
 * <p>在 Loop 执行关键路径前调用 Harness 判定，确保循环优化不会绕过约束。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoopHarnessMediator {

    private final HarnessEngine harnessEngine;

    /**
     * 在 Loop 继续前进行 Harness 校验
     *
     * @param loopContext 循环上下文
     * @param level       Harness 切入层级
     * @return 若 Harness 阻断则返回 ABORT/HUMAN，否则返回 null 让 Loop 继续
     */
    public LoopOutcome checkBeforeLoop(LoopContext loopContext, HarnessLevel level) {
        HarnessContext harnessContext = HarnessContext.builder()
                .craftId(loopContext.getCraftId())
                .userId(loopContext.getUserId())
                .goal(loopContext.getGoal())
                .level(level)
                .mode(loopContext.getMode())
                .plan(loopContext.getPlan())
                .budgetUsed(loopContext.getBudgetUsed())
                .budgetTotal(loopContext.getBudgetTotal())
                .loopRound(loopContext.getCurrentRound())
                .build();

        HarnessDecision decision = harnessEngine.evaluate(harnessContext);
        return translate(decision, loopContext);
    }

    /**
     * 将 Harness 决策转换为 Loop 结果
     */
    public LoopOutcome translate(HarnessDecision decision, LoopContext loopContext) {
        return switch (decision.getAction()) {
            case ALLOW, WARN -> null; // 不干预 Loop
            case DEGRADE -> {
                loopContext.setAttribute("harnessDegrade", true);
                loopContext.setAttribute("harnessReason", decision.getReason());
                yield null; // Loop 继续，但可读取 degrade 标记降级执行
            }
            case BLOCK -> LoopOutcome.abort("Harness 阻断: " + decision.getReason());
            case HUMAN -> LoopOutcome.human("Harness 要求人工确认: " + decision.getReason());
        };
    }

    /**
     * 判断当前 Harness 决策是否允许 Loop 继续
     */
    public boolean canLoopContinue(HarnessDecision decision) {
        return decision != null && decision.isAllowed();
    }
}
