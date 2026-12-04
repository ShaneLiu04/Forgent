package com.simon.agentcraft.entity.vo;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * RAG 评测结果明细 VO
 */
@Data
public class RagEvalResultVO {

    /** 问题 ID */
    private Long questionId;

    /** 问题文本 */
    private String query;

    /** 生成答案 */
    private String generatedAnswer;

    /** 召回切片 ID 列表 */
    private List<String> retrievedChunkIds;

    /** 单条指标映射 */
    private Map<String, Object> metrics;
}
