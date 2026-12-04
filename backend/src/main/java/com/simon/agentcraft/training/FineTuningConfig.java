package com.simon.agentcraft.training;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 微调配置属性
 * <p>对应 application.yml 中的 agentcraft.finetuning 节点，用于配置 LoRA 微调参数。</p>
 */
@Data
@ConfigurationProperties(prefix = "agentcraft.finetuning")
public class FineTuningConfig {

    /** 模型名称 */
    private String modelName = "agentcraft-planner";

    /** 基础模型 */
    private String baseModel = "Qwen2.5-14B-Instruct";

    /** LoRA 秩 */
    private int loraRank = 64;

    /** LoRA 缩放系数 */
    private int loraAlpha = 128;

    /** 学习率 */
    private double learningRate = 1e-4;

    /** 批次大小 */
    private int batchSize = 4;

    /** 训练轮数 */
    private int epochs = 3;

    /** 数据集基础路径 */
    private String datasetPath = "/data/training";
}
