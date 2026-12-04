package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

import com.simon.agentcraft.tenant.TenantTable;

/**
 * 对话消息实体（核心）
 * 对应数据表: qa_message
 */
@Data
@TenantTable
@TableName("qa_message")
public class QaMessage {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 关联会话ID */
    private Long conversationId;

    /** 角色: user/assistant */
    private String role;

    /** 消息内容（支持Markdown） */
    private String content;

    /** 文档来源 JSON（文档名、页码、片段） */
    private String sources;

    /** 答案溯源 JSON（句子与知识库片段的对应关系） */
    private String provenance;

    /** ReAct 推理链 JSON（思考→行动→观察） */
    private String agentTrace;

    /** Tool 调用记录 JSON */
    private String mcpCalls;

    /** 自纠错审查日志 JSON */
    private String reflectionLog;

    /** 是否命中兜底回答 */
    private Integer isFallback;

    /** 反馈: 1有用 -1无用 0未评 */
    private Integer feedback;

    /** Token 消耗 */
    private Integer tokensUsed;

    /** 响应时间（毫秒） */
    private Integer responseTime;

    /** A/B 实验命中信息 JSON：[{type, experimentId, variantId}] */
    private String abExperiments;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
