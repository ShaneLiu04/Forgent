package com.simon.agentcraft.loop.reviewer;

import com.simon.agentcraft.craft.AutoPlanner;
import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.loop.api.LoopContext;
import com.simon.agentcraft.loop.api.LoopOutcome;
import com.simon.agentcraft.loop.api.LoopStatus;
import com.simon.agentcraft.swarm.ReviewerResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewerLoopTest {

    private final ReviewerLoop reviewerLoop = new ReviewerLoop();

    @Test
    void shouldRetryOnFirstFailure() {
        LoopContext ctx = LoopContext.builder().build();
        ReviewerResult result = ReviewerResult.builder()
                .passed(false)
                .feedback("事实性不足")
                .retryHint("补充来源")
                .build();

        ctx.setAttribute("reviewerResult", result);
        LoopOutcome outcome = reviewerLoop.evaluate(ctx);

        assertThat(outcome.getStatus()).isEqualTo(LoopStatus.RETRY);
    }

    @Test
    void shouldReplanAfterRetryExhausted() {
        LoopContext ctx = LoopContext.builder().build();
        ctx.setAttribute("reviewerRetryCount", 1); // 已重试过
        ReviewerResult result = ReviewerResult.builder()
                .passed(false)
                .feedback("结构不完整")
                .retryHint("补充章节")
                .build();

        ctx.setAttribute("reviewerResult", result);
        LoopOutcome outcome = reviewerLoop.evaluate(ctx);

        assertThat(outcome.getStatus()).isEqualTo(LoopStatus.REPLAN);
    }

    @Test
    void shouldContinueWhenReviewerPassed() {
        LoopContext ctx = LoopContext.builder().build();
        ReviewerResult result = ReviewerResult.builder().passed(true).build();

        ctx.setAttribute("reviewerResult", result);
        LoopOutcome outcome = reviewerLoop.evaluate(ctx);

        assertThat(outcome.getStatus()).isEqualTo(LoopStatus.CONTINUE);
    }

    @Test
    void shouldSuggestExpandForIncompleteFeedback() {
        ReviewerResult result = ReviewerResult.builder()
                .passed(false)
                .feedback("内容结构遗漏")
                .build();

        assertThat(reviewerLoop.suggestAdjustment(result))
                .isEqualTo(AutoPlanner.AdjustmentAction.EXPAND);
    }
}
