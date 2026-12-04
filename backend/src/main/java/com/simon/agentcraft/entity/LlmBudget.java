package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * LLM 预算实体
 * 记录用户月度预算与已使用金额
 */
@Data
@TableName("llm_budget")
public class LlmBudget {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户 ID */
    private Long userId;

    /** 月度预算（元） */
    private BigDecimal monthlyBudget;

    /** 已使用金额（元） */
    private BigDecimal usedAmount;

    /** 预警阈值（如 0.80 表示 80%） */
    private BigDecimal alertThreshold;

    /** 预算重置日期（每月 1 号） */
    private LocalDate resetDate;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
