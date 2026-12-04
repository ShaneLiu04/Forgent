package com.simon.agentcraft.loop.api;

import lombok.Builder;
import lombok.Data;

import java.util.HashMap;
import java.util.Map;

/**
 * Loop 单次迭代结果
 */
@Data
@Builder
public class LoopOutcome {

    /** 结果状态 */
    private LoopStatus status;

    /** 原因说明 */
    private String reason;

    /** 当前轮次 */
    private int round;

    /** 扩展信息（如 retryHint、newPlan、deviation 等） */
    @Builder.Default
    private Map<String, Object> metadata = new HashMap<>();

    public static LoopOutcome complete(String reason) {
        return LoopOutcome.builder().status(LoopStatus.COMPLETE).reason(reason).build();
    }

    public static LoopOutcome retry(String reason) {
        return LoopOutcome.builder().status(LoopStatus.RETRY).reason(reason).build();
    }

    public static LoopOutcome replan(String reason) {
        return LoopOutcome.builder().status(LoopStatus.REPLAN).reason(reason).build();
    }

    public static LoopOutcome abort(String reason) {
        return LoopOutcome.builder().status(LoopStatus.ABORT).reason(reason).build();
    }

    public static LoopOutcome human(String reason) {
        return LoopOutcome.builder().status(LoopStatus.HUMAN).reason(reason).build();
    }

    public static LoopOutcome continueLoop(String reason) {
        return LoopOutcome.builder().status(LoopStatus.CONTINUE).reason(reason).build();
    }

    public boolean isTerminal() {
        return status == LoopStatus.COMPLETE || status == LoopStatus.ABORT || status == LoopStatus.HUMAN;
    }
}
