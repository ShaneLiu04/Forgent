package com.simon.agentcraft.rl;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 状态转移记录（Trajectory 中的单步经验）
 *
 * <p>存储 (s, a, r, s', done) 五元组，用于 PPO 训练。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Transition {

    /** 当前状态 */
    private State state;

    /** 执行动作 */
    private Action action;

    /** 即时奖励 */
    private double reward;

    /** 下一状态 */
    private State nextState;

    /** 是否终止 */
    private boolean done;

    /** 动作对数概率（策略网络输出，用于 PPO 裁剪） */
    private double logProb;

    /**
     * 计算 TD 误差（用于优势函数估计）
     *
     * @param value 当前状态价值估计
     * @param nextValue 下一状态价值估计
     * @param gamma 折扣因子
     * @return TD 误差 δ = r + γV(s') - V(s)
     */
    public double tdError(double value, double nextValue, double gamma) {
        return reward + (done ? 0 : gamma * nextValue) - value;
    }
}
