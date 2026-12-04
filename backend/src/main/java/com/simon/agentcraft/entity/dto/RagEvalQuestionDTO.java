package com.simon.agentcraft.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * RAG 评测问题 DTO
 */
@Data
public class RagEvalQuestionDTO {

    /** 评测问题 */
    @NotBlank(message = "评测问题不能为空")
    @Size(max = 2000, message = "评测问题长度不能超过 2000")
    private String query;

    /** 期望答案 */
    @Size(max = 4000, message = "期望答案长度不能超过 4000")
    private String expectedAnswer;

    /** 期望命中的切片 ID 列表 */
    private List<String> expectedChunkIds;

    /** 相关知识库 ID 列表 */
    private List<Long> relevantKbIds;
}
