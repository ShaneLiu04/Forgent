package com.simon.agentcraft.entity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * RAG 评测问题批量添加请求 DTO
 */
@Data
public class RagEvalQuestionBatchDTO {

    /** 问题列表 */
    @NotEmpty(message = "问题列表不能为空")
    @Valid
    private List<RagEvalQuestionDTO> questions;
}
