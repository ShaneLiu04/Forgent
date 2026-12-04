package com.simon.agentcraft.entity.vo;

import lombok.Data;

import java.util.List;

/**
 * RAG 评测聚合指标 VO
 */
@Data
public class RagEvalMetricsVO {

    /** Recall@K 列表，依次为 K=1/3/5 的平均召回率 */
    private List<Double> recallAtK;

    /** 平均倒数排名（Mean Reciprocal Rank） */
    private Double mrr;

    /** 平均答案相关性评分（0-5） */
    private Double answerRelevance;

    /** 平均忠实度评分（0-5） */
    private Double faithfulness;

    /** 平均上下文精确率 */
    private Double contextPrecision;

    /** 平均响应延迟（毫秒） */
    private Double averageLatencyMs;
}
