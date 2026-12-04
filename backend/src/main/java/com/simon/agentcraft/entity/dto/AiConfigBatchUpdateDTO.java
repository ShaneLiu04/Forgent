package com.simon.agentcraft.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.HashMap;
import java.util.Map;

/**
 * AI 配置批量更新请求
 */
@Data
public class AiConfigBatchUpdateDTO {

    /**
     * 待更新配置项，key 为 config_key，value 为目标值。
     * 示例：{"rag.vector_top_k": "15", "llm.model": "qwen-max"}
     */
    private Map<@NotBlank(message = "配置键不能为空") String,
                @NotBlank(message = "配置值不能为空") @Size(max = 512, message = "配置值长度不能超过 512") String> configs = new HashMap<>();
}
