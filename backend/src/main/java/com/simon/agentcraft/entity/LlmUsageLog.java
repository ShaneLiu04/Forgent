package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * LLM 调用日志实体
 * 按用户/会话记录每次 LLM 调用的 Token 消耗与成本
 */
@Data
@TableName("llm_usage_log")
public class LlmUsageLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户 ID */
    private Long userId;

    /** 会话 ID */
    private String sessionId;

    /** 对话 ID */
    private Long conversationId;

    /** 模型名称，如 qwen-plus、gpt-4o */
    private String model;

    /** 输入 Token 数 */
    private Integer inputTokens;

    /** 输出 Token 数 */
    private Integer outputTokens;

    /** 总 Token 数 */
    private Integer totalTokens;

    /** 成本（元） */
    private BigDecimal cost;

    /** 调用耗时（毫秒） */
    private Integer durationMs;

    /** 查询类型：RAG、CHAT、EMBEDDING 等 */
    private String queryType;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
