package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

import com.simon.agentcraft.tenant.TenantTable;

/**
 * 对话会话实体
 * 对应数据表: qa_conversation
 */
@Data
@TenantTable
@TableName("qa_conversation")
public class QaConversation {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 关联用户ID */
    private Long userId;

    /** 会话标题（首次提问自动生成） */
    private String title;

    /** 关联的知识库ID列表 JSON，如 [1, 2, 3] */
    private String kbIds;

    /** 消息条数 */
    private Integer messageCount;

    /** 最后活跃时间 */
    private LocalDateTime lastActive;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
