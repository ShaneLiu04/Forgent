package com.simon.agentcraft.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * RAG 评测运行记录 VO
 */
@Data
public class RagEvalRunVO {

    /** 评测运行 UUID */
    private String runId;

    /** 数据集 ID */
    private Long datasetId;

    /** 状态: running/completed/failed */
    private String status;

    /** 聚合指标 */
    private RagEvalMetricsVO metrics;

    /** 总问题数 */
    private Integer totalQuestions;

    /** 已完成问题数 */
    private Integer completedQuestions;

    /** 创建时间 */
    private LocalDateTime createTime;
}
