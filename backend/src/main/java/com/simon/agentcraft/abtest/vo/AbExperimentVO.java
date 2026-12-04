package com.simon.agentcraft.abtest.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * A/B 实验列表/详情 VO
 */
@Data
public class AbExperimentVO {

    private Long id;
    private String name;
    private String type;
    private String status;
    private Integer trafficPercent;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Long createdBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private List<AbExperimentVariantVO> variants;
}
