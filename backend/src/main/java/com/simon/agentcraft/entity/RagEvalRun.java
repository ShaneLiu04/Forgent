package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * RAG 评测运行记录实体
 * 对应数据表: rag_eval_run
 */
@Data
@TableName("rag_eval_run")
public class RagEvalRun {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 评测运行 UUID */
    private String runId;

    /** 所属数据集 ID */
    private Long datasetId;

    /** 状态: running/completed/failed */
    private String status;

    /** 聚合指标 JSON */
    private String metricsJson;

    /** 运行配置 JSON */
    private String configJson;

    /** 总问题数 */
    private Integer totalQuestions;

    /** 已完成问题数 */
    private Integer completedQuestions;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 完成时间 */
    private LocalDateTime completeTime;
}
