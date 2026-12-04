package com.simon.agentcraft.entity.studio;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 自定义 Agent 实体
 * 对应数据表: custom_agent
 */
@Data
@TableName("custom_agent")
public class CustomAgent {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** Agent 唯一标识 */
    private String agentKey;

    /** Agent 名称 */
    private String name;

    /** 描述 */
    private String description;

    /** 系统提示词 */
    private String systemPrompt;

    /** 默认模型 */
    private String modelName;

    /** 对话温度 */
    private BigDecimal temperature;

    /** 输出风格：concise/detailed/structured */
    private String outputStyle;

    /** 绑定知识库 ID 列表（JSON 数组） */
    private String kbIds;

    /** 绑定工具/MCP ID 列表（JSON 数组） */
    private String toolIds;

    /** 审查模型 */
    private String reviewerModel;

    /** 状态：ACTIVE / DISABLED */
    private String status;

    /** 创建者用户ID */
    private Long userId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
