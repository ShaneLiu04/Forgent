package com.simon.agentcraft.abtest.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * A/B 实验分组（Variant）实体
 * 对应数据表: ab_experiment_variant
 *
 * <p>设计要点：
 * 1. 同一实验下 variant 权重之和应为 100，ExperimentRouter 按权重区间做稳定哈希分配。
 * 2. model_name + temperature 作为模型缓存键，支持同一实验下不同模型/温度的对比。
 * 3. prompt_template 指向 classpath:prompts/ 下的模板文件名，为空时沿用默认模板。
 * 4. rag_param_overrides 为 JSON，运行时覆盖 AiConfigHolder 中的 RAG 参数快照。
 * 5. status 允许单独禁用某个 variant，禁用后该分组不再接收流量。
 */
@Data
@TableName("ab_experiment_variant")
public class AbExperimentVariant {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属实验ID */
    private Long experimentId;

    /** 分组名称 */
    private String name;

    /** 分组权重 (0-100) */
    private Integer weight;

    /** 模型名称 */
    private String modelName;

    /** 模型温度 */
    private Double temperature;

    /** Prompt 模板文件名，如 knowledge_qa_v1 */
    private String promptTemplate;

    /** RAG 参数覆盖 JSON */
    private String ragParamOverrides;

    /** 状态: active / disabled */
    private String status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
