package com.simon.agentcraft.abtest.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

/**
 * A/B 实验 Variant 创建/更新 DTO
 */
@Data
public class AbExperimentVariantDTO {

    private Long id;

    @NotBlank(message = "分组名称不能为空")
    @Size(max = 100, message = "分组名称长度不能超过 100")
    private String name;

    @NotNull(message = "权重不能为空")
    @Min(value = 0, message = "权重不能小于 0")
    @Max(value = 100, message = "权重不能大于 100")
    private Integer weight;

    @Size(max = 100, message = "模型名称长度不能超过 100")
    private String modelName;

    private Double temperature;

    @Size(max = 100, message = "模板名称长度不能超过 100")
    private String promptTemplate;

    /** RAG 参数覆盖 JSON 字符串 */
    private String ragParamOverrides;

    @NotBlank(message = "variant 状态不能为空")
    @Pattern(regexp = "active|disabled", message = "variant 状态只能是 active/disabled")
    private String status;
}
