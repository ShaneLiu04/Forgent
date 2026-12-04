package com.simon.agentcraft.rl;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 强化学习配置属性
 *
 * <p>对应 application.yml 中的 agentcraft.rl 节点。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "agentcraft.rl")
public class RlConfig {

    /** 是否启用强化学习 */
    private boolean enabled = false;

    /** 学习率 */
    private double learningRate = 0.01;

    /** 折扣因子（未来奖励衰减率） */
    private double gamma = 0.99;

    /** GAE 参数（优势估计 lambda） */
    private double lambda = 0.95;

    /** PPO 裁剪系数 epsilon */
    private double clipEpsilon = 0.2;

    /** 每个批次训练轮数 */
    private int epochs = 4;

    /** 批次大小 */
    private int batchSize = 32;

    /** 探索率（ε-greedy 的 ε） */
    private double explorationRate = 0.2;

    /** 最小样本数触发训练 */
    private int minSamplesForTraining = 50;

    /** 决策表最大条目数（防止无限膨胀） */
    private int maxPolicyTableSize = 10000;

    /** Checkpoint 保存路径 */
    private String checkpointPath = "./rl-checkpoints";

    /** 训练调度 cron 表达式（默认每天凌晨 2:00） */
    private String trainingCron = "0 0 2 * * ?";

    /** 价值网络学习率 */
    private double valueLearningRate = 0.005;

    /** 熵正则化系数（鼓励探索） */
    private double entropyCoef = 0.01;

    /** 最大优势裁剪值 */
    private double maxAdvantageClip = 10.0;

    /** 状态价值初始化默认值 */
    private double defaultStateValue = 0.0;

    /** 策略平滑更新系数（EMA） */
    private double policySmoothing = 0.9;
}
