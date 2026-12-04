package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * RAG 评测结果明细实体
 * 对应数据表: rag_eval_result
 */
@Data
@TableName("rag_eval_result")
public class RagEvalResult {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 评测运行 UUID */
    private String runId;

    /** 问题 ID */
    private Long questionId;

    /** 问题文本 */
    private String query;

    /** 生成答案 */
    private String generatedAnswer;

    /** 召回切片 ID 列表（JSON 字符串） */
    private String retrievedChunkIds;

    /** 单条指标 JSON */
    private String metricsJson;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
