package com.simon.agentcraft.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.Map;

/**
 * RAG 评测运行请求 DTO
 */
@Data
public class RagEvalRunRequestDTO {

    /** 数据集 ID */
    @NotNull(message = "数据集 ID 不能为空")
    private Long datasetId;

    /** 配置覆盖项（key 与 AiConfigHolder 配置键对应，如 rag.vector_top_k） */
    private Map<String, String> configOverrides;
}
