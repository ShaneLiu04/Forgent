package com.simon.agentcraft.loop.reviewer;

import com.simon.agentcraft.craft.AutoPlanner;
import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.loop.api.Loop;
import com.simon.agentcraft.loop.api.LoopContext;
import com.simon.agentcraft.loop.api.LoopOutcome;
import com.simon.agentcraft.swarm.ReviewerResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Reviewer 检查点循环
 *
 * <p>当 Swarm 中 Reviewer 判定未通过时，根据轮次决定重试或重规划。</p>
 */
@Slf4j
@Component
@Order(20)
public class ReviewerLoop implements Loop {

    private static final String REVIEWER_RESULT_KEY = "reviewerResult";
    private static final String REVIEWER_RETRY_COUNT_KEY = "reviewerRetryCount";

    @Override
    public String name() {
        return "reviewer";
    }

    @Override
    public LoopOutcome evaluate(LoopContext context) {
        Object resultObj = context.getAttribute(REVIEWER_RESULT_KEY);
        if (!(resultObj instanceof ReviewerResult result)) {
            return LoopOutcome.continueLoop("无 Reviewer 结果");
        }

        // 已通过
        if (result.isPassed()) {
            return LoopOutcome.continueLoop("Reviewer 通过");
        }

        int retryCount = getRetryCount(context);
        if (retryCount < 1) {
            context.setAttribute(REVIEWER_RETRY_COUNT_KEY, retryCount + 1);
            context.setAttribute("reviewerRetryHint", result.getRetryHint());
            log.info("[ReviewerLoop] Reviewer 未通过，触发步骤重试: {}", result.getFeedback());
            return LoopOutcome.retry("Reviewer 未通过，重试当前步骤: " + result.getFeedback());
        }

        // 重试次数用尽，触发重规划
        log.info("[ReviewerLoop] Reviewer 重试次数用尽，触发重规划: {}", result.getFeedback());
        context.setAttribute("reviewerFeedback", result.getFeedback());
        return LoopOutcome.replan("Reviewer 多次未通过，重新规划: " + result.getFeedback());
    }

    /**
     * 根据 Reviewer 反馈调整步骤描述（与 AutoPlanner.adjust REVISE 配合）
     */
    public void applyRetryHint(CraftTask plan, String stepId, String retryHint) {
        if (plan == null || stepId == null) return;
        plan.getSteps().stream()
                .filter(s -> s.getId().equals(stepId))
                .findFirst()
                .ifPresent(step -> {
                    String adjusted = step.getDescription() + "\n【Reviewer 反馈需修正】" + retryHint;
                    step.setDescription(adjusted);
                    step.setStatus(CraftTask.Step.Status.PENDING);
                    step.setOutput(null);
                    step.setError(null);
                });
    }

    /**
     * 建议使用的重规划动作
     */
    public AutoPlanner.AdjustmentAction suggestAdjustment(ReviewerResult result) {
        if (result == null || result.isPassed()) {
            return AutoPlanner.AdjustmentAction.CONTINUE;
        }
        String feedback = result.getFeedback() != null ? result.getFeedback() : "";
        if (feedback.contains("结构") || feedback.contains("遗漏") || feedback.contains("不完整")) {
            return AutoPlanner.AdjustmentAction.EXPAND;
        }
        if (feedback.contains("冗余") || feedback.contains("过长") || feedback.contains("超出范围")) {
            return AutoPlanner.AdjustmentAction.COMPRESS;
        }
        return AutoPlanner.AdjustmentAction.REVISE;
    }

    private int getRetryCount(LoopContext context) {
        Object count = context.getAttribute(REVIEWER_RETRY_COUNT_KEY);
        return count instanceof Number n ? n.intValue() : 0;
    }
}
