package com.simon.agentcraft.billing.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 订阅实体
 * 记录租户/用户的订阅计划、配额和使用情况
 */
@Data
@TableName("subscription")
public class Subscription {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 租户ID */
    private String tenantId;

    /** 用户ID */
    private Long userId;

    /** 计费计划：FREE/STARTER/PROFESSIONAL/ENTERPRISE */
    private String plan;

    /** 状态：ACTIVE/SUSPENDED/CANCELLED/EXPIRED */
    private String status;

    /** 开始日期 */
    private LocalDate startDate;

    /** 结束日期 */
    private LocalDate endDate;

    /** Token 配额 */
    private Long tokenQuota;

    /** 已使用 Token 数 */
    private Long usedTokens;

    /** 功能配额 JSON（各功能使用次数上限） */
    private String featureQuotas;

    /** 座位数 */
    private Integer seatCount;

    /** 价格 */
    private BigDecimal price;

    /** 计费周期：MONTHLY/QUARTERLY/YEARLY */
    private String billingCycle;

    /** 是否自动续费 */
    private Boolean autoRenew;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
