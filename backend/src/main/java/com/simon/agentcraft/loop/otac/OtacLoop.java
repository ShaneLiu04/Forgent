package com.simon.agentcraft.loop.otac;

import com.simon.agentcraft.craft.CraftEngine;
import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.loop.api.Loop;
import com.simon.agentcraft.loop.api.LoopContext;
import com.simon.agentcraft.loop.api.LoopOutcome;
import com.simon.agentcraft.loop.api.LoopStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * OTAC 外层循环
 *
 * <p>在 CraftEngine.executeComplex 的 Check 阶段触发，根据执行结果决定：</p>
 * <ul>
 *   <li>COMPLETE - 结果质量通过，任务完成</li>
 *   <li>REPLAN - 质量不达标，回到 Think 阶段重新规划</li>
 *   <li>ABORT - 预算耗尽或无法修复，终止任务</li>
 *   <li>HUMAN - 需要人工确认</li>
 * </ul>
 */
@Slf4j
@Component
@Order(10)
public class OtacLoop implements Loop {

    @Override
    public String name() {
        return "otac";
    }

    @Override
    public LoopOutcome evaluate(LoopContext context) {
        if (context.getMode() != CraftEngine.ExecutionMode.COMPLEX
                && context.getMode() != CraftEngine.ExecutionMode.COLLABORATIVE) {
            return LoopOutcome.continueLoop("非 COMPLEX/COLLABORATIVE 模式，跳过 OTAC");
        }

        CraftTask plan = context.getPlan();
        if (plan == null) {
            return LoopOutcome.replan("缺少执行计划，需要重新规划");
        }

        // 计划已中止/失败
        if (plan.getStatus() == CraftTask.Status.ABORTED || plan.getStatus() == CraftTask.Status.FAILED) {
            if (context.isExhausted()) {
                return LoopOutcome.abort("计划已失败且循环轮次耗尽: " + plan.getAbortReason());
            }
            return LoopOutcome.replan("计划执行失败，重新规划: " + plan.getAbortReason());
        }

        // 计划已暂停（人机协作）
        if (plan.getStatus() == CraftTask.Status.PAUSED) {
            return LoopOutcome.human("检查点暂停，等待人工确认");
        }

        // 结构检查通过：交给 Reviewer / Reflection 继续判定；全部 CONTINUE 时由 LoopEngine 收敛为 COMPLETE
        return LoopOutcome.continueLoop("OTAC 结构检查通过");
    }
}
