package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * RAG 评测问题实体
 * 对应数据表: rag_eval_question
 */
@Data
@TableName("rag_eval_question")
public class RagEvalQuestion {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属数据集 ID */
    private Long datasetId;

    /** 评测问题 */
    private String query;

    /** 期望答案 */
    private String expectedAnswer;

    /** 期望命中的切片 ID 列表（JSON 字符串） */
    private String expectedChunkIds;

    /** 相关知识库 ID 列表（JSON 字符串） */
    private String relevantKbIds;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
