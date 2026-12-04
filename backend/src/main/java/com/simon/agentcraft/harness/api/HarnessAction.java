package com.simon.agentcraft.harness.api;

/**
 * Harness 决策动作枚举
 *
 * <p>定义约束治理系统对一次执行请求可能做出的决策：</p>
 * <ul>
 *   <li>ALLOW - 允许继续执行</li>
 *   <li>WARN - 允许执行但附带警告（如免责声明、低置信度）</li>
 *   <li>BLOCK - 阻断执行并返回原因</li>
 *   <li>DEGRADE - 允许执行但降级（如使用兜底回答、减少工具调用）</li>
 *   <li>HUMAN - 暂停并等待人工确认</li>
 * </ul>
 */
public enum HarnessAction {
    ALLOW,
    WARN,
    BLOCK,
    DEGRADE,
    HUMAN
}
