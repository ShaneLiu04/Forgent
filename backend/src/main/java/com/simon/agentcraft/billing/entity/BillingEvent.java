package com.simon.agentcraft.billing.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 计费事件实体
 * 记录每一次计费扣减事件（Token、功能、座位等）
 */
@Data
@TableName("billing_event")
public class BillingEvent {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 租户ID */
    private String tenantId;

    /** 用户ID */
    private Long userId;

    /** 事件类型：TOKEN_CHARGE/FEATURE_CHARGE/SEAT_CHARGE/OVERAGE */
    private String eventType;

    /** 资源类型：llm/rag/knowledge_upload/doc_parse/web_search/craft/memory */
    private String resourceType;

    /** 资源ID（如对话ID、任务ID等） */
    private String resourceId;

    /** 数量（Token 数或功能调用次数） */
    private Long amount;

    /** 费用 */
    private BigDecimal cost;

    /** 货币：CNY/USD */
    private String currency;

    /** 状态：SUCCESS/FAILED/PENDING */
    private String status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
