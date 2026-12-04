package com.simon.agentcraft.abtest.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * A/B 实验创建/更新 DTO
 */
@Data
public class AbExperimentDTO {

    private Long id;

    @NotBlank(message = "实验名称不能为空")
    @Size(max = 200, message = "实验名称长度不能超过 200")
    private String name;

    @NotBlank(message = "实验类型不能为空")
    @Pattern(regexp = "prompt|model|rag_param", message = "实验类型只能是 prompt/model/rag_param")
    private String type;

    @NotNull(message = "流量百分比不能为空")
    @Min(value = 0, message = "流量百分比不能小于 0")
    @Max(value = 100, message = "流量百分比不能大于 100")
    private Integer trafficPercent;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    @NotEmpty(message = "至少配置一个 variant")
    private List<AbExperimentVariantDTO> variants;
}
