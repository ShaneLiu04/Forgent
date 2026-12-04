package com.simon.agentcraft.rl;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 强化学习动作定义
 *
 * <p>动作空间包含四种核心动作，指导 CraftEngine 在 OTAC 循环中的决策。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Action {

    /** 动作类型 */
    private ActionType type;

    /** 动作参数（如工具名称、模型名称等） */
    private String parameter;

    /** 动作置信度（策略网络输出） */
    private double confidence;

    public Action(ActionType type) {
        this.type = type;
        this.confidence = 1.0;
    }

    public Action(ActionType type, String parameter) {
        this.type = type;
        this.parameter = parameter;
        this.confidence = 1.0;
    }

    public Action(ActionType type, double confidence) {
        this.type = type;
        this.confidence = confidence;
    }

    /**
     * 动作类型枚举
     */
    public enum ActionType {
        /** 选择工具：为当前步骤选择最佳工具 */
        SELECT_TOOL,
        /** 调整模型：切换 LLM 模型或调整温度参数 */
        ADJUST_MODEL,
        /** 修改计划：重新规划、插入或跳过步骤 */
        MODIFY_PLAN,
        /** 请求协商：在人机协作模式下请求人类确认 */
        REQUEST_NEGOTIATION,
        /** 继续执行：保持当前策略不变 */
        CONTINUE
    }
}
