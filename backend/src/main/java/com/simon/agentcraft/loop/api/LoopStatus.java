package com.simon.agentcraft.loop.api;

/**
 * Loop 执行结果状态
 */
public enum LoopStatus {
    CONTINUE,   // 继续下一轮迭代
    RETRY,      // 重试当前步骤
    REPLAN,     // 重新规划
    ABORT,      // 终止执行
    HUMAN,      // 暂停等待人工确认
    COMPLETE    // 完成，退出循环
}
