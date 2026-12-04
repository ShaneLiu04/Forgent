package com.simon.agentcraft.training;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 微调任务实体
 * <p>记录模型微调任务的完整生命周期，包括数据集路径、LoRA 适配器路径和训练指标。</p>
 */
@Data
@TableName("fine_tuning_job")
public class FineTuningJob {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 模型名称 */
    private String modelName;

    /** 基础模型 */
    private String baseModel;

    /** 状态：PENDING / TRAINING / COMPLETED / FAILED */
    private String status;

    /** 训练数据集路径 */
    private String datasetPath;

    /** LoRA 适配器路径 */
    private String loraPath;

    /** 训练指标（JSON：loss、accuracy 等） */
    private String metrics;

    /** 开始时间 */
    private LocalDateTime startedAt;

    /** 完成时间 */
    private LocalDateTime completedAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;
}
