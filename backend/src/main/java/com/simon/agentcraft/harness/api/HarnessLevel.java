package com.simon.agentcraft.harness.api;

/**
 * Harness 切入层级
 *
 * <p>标识约束治理在完整执行链路中的插入位置，便于统一审计与策略配置。</p>
 */
public enum HarnessLevel {
    PRE_INPUT,      // 输入到达系统后、进入执行前
    PRE_EXECUTION,  // 计划生成后、实际执行前
    PER_STEP,       // 每个执行步骤前后
    POST_OUTPUT,    // 输出生成后、返回给调用者前
    PRE_CALLBACK    // 对外回调/事件回推前
}
