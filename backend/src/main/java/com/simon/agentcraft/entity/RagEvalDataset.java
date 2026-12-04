package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * RAG 评测数据集实体
 * 对应数据表: rag_eval_dataset
 */
@Data
@TableName("rag_eval_dataset")
public class RagEvalDataset {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 数据集名称 */
    private String name;

    /** 数据集描述 */
    private String description;

    /** 状态: active/archived */
    private String status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
