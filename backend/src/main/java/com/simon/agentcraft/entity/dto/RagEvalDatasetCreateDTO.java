package com.simon.agentcraft.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * RAG 评测数据集创建请求 DTO
 */
@Data
public class RagEvalDatasetCreateDTO {

    /** 数据集名称 */
    @NotBlank(message = "数据集名称不能为空")
    @Size(max = 100, message = "数据集名称长度不能超过 100")
    private String name;

    /** 数据集描述 */
    @Size(max = 500, message = "数据集描述长度不能超过 500")
    private String description;
}
