package com.simon.agentcraft.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Craft 恢复执行请求
 */
@Data
@Schema(name = "CraftResumeRequestDTO", description = "Craft 恢复执行请求")
public class CraftResumeRequestDTO {

    @Schema(description = "人工响应内容", required = true)
    @NotBlank(message = "人工响应不能为空")
    @Size(max = 2000, message = "响应长度不能超过 2000")
    private String response;
}
