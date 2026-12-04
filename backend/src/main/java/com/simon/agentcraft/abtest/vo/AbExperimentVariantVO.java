package com.simon.agentcraft.abtest.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * A/B 实验 Variant VO
 */
@Data
public class AbExperimentVariantVO {

    private Long id;
    private Long experimentId;
    private String name;
    private Integer weight;
    private String modelName;
    private Double temperature;
    private String promptTemplate;
    private String ragParamOverrides;
    private String status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
