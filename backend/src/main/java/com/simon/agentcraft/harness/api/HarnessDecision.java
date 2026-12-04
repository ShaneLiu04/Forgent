package com.simon.agentcraft.harness.api;

import lombok.Builder;
import lombok.Data;

import java.util.HashMap;
import java.util.Map;

/**
 * Harness 决策结果
 */
@Data
@Builder
public class HarnessDecision {

    /** 决策动作 */
    private HarnessAction action;

    /** 决策原因（中文，便于日志与前端展示） */
    private String reason;

    /** 命中的规则/约束标识 */
    private String ruleId;

    /** 决策置信度 0.0-1.0 */
    private double confidence;

    /** 扩展元数据（如阻断类型、建议操作、阈值等） */
    @Builder.Default
    private Map<String, Object> metadata = new HashMap<>();

    public static HarnessDecision allow() {
        return HarnessDecision.builder()
                .action(HarnessAction.ALLOW)
                .reason("通过")
                .confidence(1.0)
                .build();
    }

    public static HarnessDecision allow(String reason) {
        return HarnessDecision.builder()
                .action(HarnessAction.ALLOW)
                .reason(reason)
                .confidence(1.0)
                .build();
    }

    public static HarnessDecision warn(String reason) {
        return HarnessDecision.builder()
                .action(HarnessAction.WARN)
                .reason(reason)
                .confidence(0.8)
                .build();
    }

    public static HarnessDecision warn(String reason, String ruleId) {
        return HarnessDecision.builder()
                .action(HarnessAction.WARN)
                .reason(reason)
                .ruleId(ruleId)
                .confidence(0.8)
                .build();
    }

    public static HarnessDecision block(String reason) {
        return HarnessDecision.builder()
                .action(HarnessAction.BLOCK)
                .reason(reason)
                .confidence(1.0)
                .build();
    }

    public static HarnessDecision block(String reason, String ruleId) {
        return HarnessDecision.builder()
                .action(HarnessAction.BLOCK)
                .reason(reason)
                .ruleId(ruleId)
                .confidence(1.0)
                .build();
    }

    public static HarnessDecision degrade(String reason) {
        return HarnessDecision.builder()
                .action(HarnessAction.DEGRADE)
                .reason(reason)
                .confidence(0.7)
                .build();
    }

    public static HarnessDecision human(String reason) {
        return HarnessDecision.builder()
                .action(HarnessAction.HUMAN)
                .reason(reason)
                .confidence(1.0)
                .build();
    }

    public boolean isAllowed() {
        return action == HarnessAction.ALLOW || action == HarnessAction.WARN || action == HarnessAction.DEGRADE;
    }

    public boolean isBlocked() {
        return action == HarnessAction.BLOCK || action == HarnessAction.HUMAN;
    }
}
