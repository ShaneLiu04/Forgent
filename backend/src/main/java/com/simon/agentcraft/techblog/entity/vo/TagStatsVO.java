package com.simon.agentcraft.techblog.entity.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 标签统计项
 */
@Data
public class TagStatsVO {

    private String tag;
    private Integer count;
    private BigDecimal percentage;
}
