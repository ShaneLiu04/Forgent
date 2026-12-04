package com.simon.agentcraft.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * Craft 异步执行请求
 */
@Data
@Schema(name = "CraftAsyncRequestDTO", description = "Craft 异步执行请求")
public class CraftAsyncRequestDTO {

    @Schema(description = "目标描述", required = true)
    @NotBlank(message = "目标 goal 不能为空")
    @Size(max = 2000, message = "目标长度不能超过 2000")
    private String goal;

    @Schema(description = "知识库ID列表")
    private List<Long> kbIds;
}
