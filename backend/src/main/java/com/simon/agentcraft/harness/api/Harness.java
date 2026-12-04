package com.simon.agentcraft.harness.api;

/**
 * Harness 约束接口
 *
 * <p>所有约束治理组件（安全、预算、质量、合规、协议等）均需实现此接口，
 * 由 HarnessEngine 统一编排调用。</p>
 */
public interface Harness {

    /**
     * 约束名称（用于日志、指标、审计）
     */
    String name();

    /**
     * 适用层级
     */
    default boolean supports(HarnessLevel level) {
        return true;
    }

    /**
     * 执行约束判定
     *
     * @param context 执行上下文
     * @return 决策结果
     */
    HarnessDecision evaluate(HarnessContext context);
}
